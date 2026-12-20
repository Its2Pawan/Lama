// Lama by Its2Pawan - tiny native JVM launcher (own clean-room code).
//
// Why this exists (Boss log, Android 14): the OpenJDK "java" launcher
// packed as liblama_java<major>.so starts from nativeLibraryDir, then
// re-execs $JAVA_HOME/bin/java from the writable code_cache dir, which
// Android W^X blocks with Permission denied. This launcher never execs
// anything: it dlopens libjvm.so from the extracted JRE and calls
// JNI_CreateJavaVM in-process, then invokes the game main class.
//
// It is compiled at build time (Gradle task compileLamaJvm, NDK clang,
// -fPIE -pie) into jniLibs/arm64-v8a/liblama_jvm.so so Android extracts
// it into nativeLibraryDir, the one exec-allowed location. Kotlin execs
// it with exactly the same argv it used to pass to bin/java, plus env:
//   LAMA_LIBJVM       absolute path of libjvm.so in the extracted JRE
//   LAMA_JRE_LIBDIRS  colon list of JRE native-lib dirs (namespace paths)
#include <dlfcn.h>
#include <fcntl.h>
#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <malloc.h>
#ifdef __ANDROID__
#include <android/dlext.h>
// android_create_namespace is not declared in the public NDK headers
// (dlext.h only exposes android_dlopen_ext + the opaque namespace type),
// so resolve it at runtime from libdl instead of linking against it.
#ifndef ANDROID_NAMESPACE_TYPE_SHARED
#define ANDROID_NAMESPACE_TYPE_SHARED 2
#endif
typedef struct android_namespace_t *(*CreateNamespaceFn)(
    const char *, const char *, const char *, uint64_t, const char *, void *);
static struct android_namespace_t *lama_create_namespace(const char *libdirs) {
    CreateNamespaceFn fn = (CreateNamespaceFn)dlsym(
        RTLD_DEFAULT, "android_create_namespace");
    if (!fn) {
        void *libdl = dlopen("libdl.so", RTLD_NOW);
        if (libdl) fn = (CreateNamespaceFn)dlsym(libdl, "android_create_namespace");
    }
    if (!fn) return NULL;
    return fn("lama_jre", NULL, libdirs, ANDROID_NAMESPACE_TYPE_SHARED,
              libdirs, NULL);
}
#endif

typedef jint (*CreateVMFn)(JavaVM **, void **, void *);

static void log_line(const char *msg) {
    printf("[Lama JVM] %s\n", msg);
    fflush(stdout);
}

// Load one .so by file descriptor inside our namespace. Loading by fd
// (ANDROID_DLEXT_USE_LIBRARY_FD) is what lets the linker map libraries
// that live in the app-writable extracted-JRE directory; a plain path
// dlopen of a writable-dir library is refused on modern Android.
static void *load_by_fd(const char *path, struct android_namespace_t *ns) {
#ifdef __ANDROID__
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return NULL;
    android_dlextinfo info;
    memset(&info, 0, sizeof(info));
    info.flags = ANDROID_DLEXT_USE_LIBRARY_FD;
    if (ns) {
        info.flags |= ANDROID_DLEXT_USE_NAMESPACE;
        info.library_namespace = ns;
    }
    info.library_fd = fd;
    void *h = android_dlopen_ext(path, RTLD_NOW | RTLD_GLOBAL, &info);
    close(fd);
    return h;
#else
    (void)ns;
    return dlopen(path, RTLD_NOW | RTLD_GLOBAL);
#endif
}

static void *load_lib(const char *path, struct android_namespace_t *ns) {
    void *h = load_by_fd(path, ns);
    if (!h) h = dlopen(path, RTLD_NOW | RTLD_GLOBAL);
    return h;
}

// Preload the JRE libraries libjvm and the JDK classes link against, so
// DT_NEEDED resolution inside the namespace finds them already loaded.
// Missing ones are fine (layout differs between Java 8/17/21).
static void preload_jre_libs(const char *libdirs) {
    static const char *names[] = {
        "libjli.so", "libjava.so", "libverify.so", "libzip.so",
        "libnet.so", "libnio.so", "libawt.so", "libawt_headless.so",
        "libfontmanager.so", "libfreetype.so", "libinstrument.so",
        "libmanagement.so", "libsunec.so", "libsplashscreen.so", NULL
    };
    char *dirs = strdup(libdirs ? libdirs : "");
    if (!dirs) return;
    for (char *save = NULL, *dir = strtok_r(dirs, ":", &save); dir;
         dir = strtok_r(NULL, ":", &save)) {
        for (int i = 0; names[i]; i++) {
            char path[1024];
            snprintf(path, sizeof(path), "%s/%s", dir, names[i]);
            if (access(path, R_OK) == 0) load_lib(path, NULL);
        }
    }
    free(dirs);
}

int main(int argc, char **argv) {
    // Android 14 heap tagging (MTE/TBI): OpenJDK/LWJGL native code stores
    // pointers with tag bits stripped/truncated -> "Pointer tag truncated"
    // abort (exit 134). Disable heap tagging for this process first.
#ifdef __ANDROID__
    mallopt(-204, 0); // M_BIONIC_SET_HEAP_TAGGING_LEVEL = NONE
#endif
    const char *libjvm = getenv("LAMA_LIBJVM");
    const char *libdirs = getenv("LAMA_JRE_LIBDIRS");
    if (!libjvm || !libjvm[0]) {
        fprintf(stderr, "[Lama JVM] LAMA_LIBJVM env missing - cannot start JVM\n");
        return 2;
    }
    char msg[1200];
    snprintf(msg, sizeof(msg), "loading libjvm in-process: %s", libjvm);
    log_line(msg);

    struct android_namespace_t *ns = NULL;
#ifdef __ANDROID__
    // Namespace whose search/permitted paths cover the extracted JRE lib
    // dirs, so libjvm's own dependencies resolve from there.
    if (libdirs && libdirs[0]) {
        ns = lama_create_namespace(libdirs);
        if (!ns) log_line("namespace create failed, falling back to default");
    }
#endif
    preload_jre_libs(libdirs);
    void *handle = load_lib(libjvm, ns);
    if (!handle && ns) handle = load_lib(libjvm, NULL);
    if (!handle) {
        fprintf(stderr, "[Lama JVM] dlopen libjvm failed: %s\n", dlerror());
        return 3;
    }
    CreateVMFn create_vm = (CreateVMFn)dlsym(handle, "JNI_CreateJavaVM");
    if (!create_vm) {
        fprintf(stderr, "[Lama JVM] JNI_CreateJavaVM not found: %s\n", dlerror());
        return 4;
    }

    // Parse java-style argv: options until the main class, rest are game
    // args. -cp/-classpath becomes -Djava.class.path=... for the VM.
    JavaVMOption *options = calloc((size_t)argc + 4, sizeof(JavaVMOption));
    char **owned = calloc((size_t)argc + 4, sizeof(char *));
    int n_options = 0, n_owned = 0, main_index = -1;
    for (int i = 1; i < argc; i++) {
        char *a = argv[i];
        if (strcmp(a, "-cp") == 0 || strcmp(a, "-classpath") == 0 ||
            strcmp(a, "--class-path") == 0) {
            if (i + 1 >= argc) break;
            size_t len = strlen(argv[i + 1]) + 32;
            char *opt = malloc(len);
            snprintf(opt, len, "-Djava.class.path=%s", argv[i + 1]);
            owned[n_owned++] = opt;
            options[n_options++].optionString = opt;
            i++;
        } else if (a[0] == '-' && a[1]) {
            // -Xmx/-Xms/-D.../-ea/-verbose etc: pass straight to the VM.
            // -jar is not supported (Lama always launches a main class).
            if (strcmp(a, "-jar") == 0) { i++; continue; }
            options[n_options++].optionString = a;
        } else {
            main_index = i;
            break;
        }
    }
    if (main_index < 0) {
        fprintf(stderr, "[Lama JVM] no main class in argv\n");
        return 5;
    }
    // vfprintf hook so VM fatal messages land in the launch log.
    options[n_options].optionString = "vfprintf";
    options[n_options].extraInfo = (void *)vfprintf;
    n_options++;
    options[n_options++].optionString = "-Dlama.native.launcher=true";

    JavaVMInitArgs vm_args;
    memset(&vm_args, 0, sizeof(vm_args));
    vm_args.version = JNI_VERSION_1_6;
    vm_args.nOptions = n_options;
    vm_args.options = options;
    vm_args.ignoreUnrecognized = JNI_TRUE;

    JavaVM *vm = NULL;
    JNIEnv *env = NULL;
    jint rc = create_vm(&vm, (void **)&env, &vm_args);
    if (rc != JNI_OK || !env) {
        fprintf(stderr, "[Lama JVM] JNI_CreateJavaVM failed rc=%d\n", (int)rc);
        return 6;
    }
    snprintf(msg, sizeof(msg), "JVM created, main class %s", argv[main_index]);
    log_line(msg);

    char *main_class = strdup(argv[main_index]);
    for (char *p = main_class; *p; p++) if (*p == '.') *p = '/';
    jclass cls = (*env)->FindClass(env, main_class);
    if (!cls) {
        fprintf(stderr, "[Lama JVM] main class not found: %s\n", argv[main_index]);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionDescribe(env);
        return 7;
    }
    jmethodID main_method = (*env)->GetStaticMethodID(
        env, cls, "main", "([Ljava/lang/String;)V");
    if (!main_method) {
        fprintf(stderr, "[Lama JVM] main method not found in %s\n", argv[main_index]);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionDescribe(env);
        return 8;
    }
    jclass string_cls = (*env)->FindClass(env, "java/lang/String");
    int game_argc = argc - main_index - 1;
    jobjectArray game_args = (*env)->NewObjectArray(env, game_argc, string_cls, NULL);
    for (int i = 0; i < game_argc; i++) {
        jstring s = (*env)->NewStringUTF(env, argv[main_index + 1 + i]);
        (*env)->SetObjectArrayElement(env, game_args, i, s);
        (*env)->DeleteLocalRef(env, s);
    }
    log_line("calling game main()");
    (*env)->CallStaticVoidMethod(env, cls, main_method, game_args);
    int exit_code = 0;
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        fprintf(stderr, "[Lama JVM] game main threw an exception\n");
        exit_code = 9;
    }
    // DestroyJavaVM waits for non-daemon game threads to finish.
    (*vm)->DestroyJavaVM(vm);
    snprintf(msg, sizeof(msg), "JVM finished, exit code %d", exit_code);
    log_line(msg);
    for (int i = 0; i < n_owned; i++) free(owned[i]);
    free(owned); free(options); free(main_class);
    return exit_code;
}
