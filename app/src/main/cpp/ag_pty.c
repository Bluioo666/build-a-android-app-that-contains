#define _XOPEN_SOURCE 600

#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static char **jstring_array_to_c(JNIEnv *env, jobjectArray arr) {
    if (arr == NULL) {
        char **empty = (char **)calloc(1, sizeof(char *));
        return empty;
    }
    jsize len = (*env)->GetArrayLength(env, arr);
    char **res = (char **)calloc((size_t)len + 1, sizeof(char *));
    if (!res) return NULL;
    for (jsize i = 0; i < len; i++) {
        jstring jstr = (jstring)(*env)->GetObjectArrayElement(env, arr, i);
        if (jstr != NULL) {
            const char *utf = (*env)->GetStringUTFChars(env, jstr, NULL);
            if (utf) {
                res[i] = strdup(utf);
                (*env)->ReleaseStringUTFChars(env, jstr, utf);
            }
            (*env)->DeleteLocalRef(env, jstr);
        }
    }
    res[len] = NULL;
    return res;
}

static void free_c_array(char **arr) {
    if (!arr) return;
    for (size_t i = 0; arr[i] != NULL; i++) {
        free(arr[i]);
    }
    free(arr);
}

JNIEXPORT jint JNICALL
Java_com_antigravity_terminal_pty_NativePty_createSubprocess(
    JNIEnv *env,
    jobject thiz,
    jstring jCmd,
    jstring jCwd,
    jobjectArray jArgs,
    jobjectArray jEnvVars,
    jint rows,
    jint cols,
    jintArray jPidOut
) {
    (void)thiz;

    const char *cmd = (*env)->GetStringUTFChars(env, jCmd, NULL);
    const char *cwd = (*env)->GetStringUTFChars(env, jCwd, NULL);
    char **argv = jstring_array_to_c(env, jArgs);
    char **envp = jstring_array_to_c(env, jEnvVars);

    if (!cmd || !cwd || !argv || !envp) {
        if (cmd) (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
        if (cwd) (*env)->ReleaseStringUTFChars(env, jCwd, cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -1;
    }

    int ptm = open("/dev/ptmx", O_RDWR | O_CLOEXEC);
    if (ptm < 0) {
        (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
        (*env)->ReleaseStringUTFChars(env, jCwd, cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -1;
    }

    if (grantpt(ptm) != 0 || unlockpt(ptm) != 0) {
        close(ptm);
        (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
        (*env)->ReleaseStringUTFChars(env, jCwd, cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -1;
    }

    char devname[128];
    if (ptsname_r(ptm, devname, sizeof(devname)) != 0) {
        close(ptm);
        (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
        (*env)->ReleaseStringUTFChars(env, jCwd, cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -1;
    }

    struct termios tios;
    if (tcgetattr(ptm, &tios) == 0) {
#ifdef IUTF8
        tios.c_iflag |= IUTF8;
#endif
        tios.c_lflag |= (ICANON | ECHO | ECHOE | ECHOK | ISIG);
        tcsetattr(ptm, TCSANOW, &tios);
    }

    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    ioctl(ptm, TIOCSWINSZ, &ws);

    pid_t pid = fork();
    if (pid < 0) {
        close(ptm);
        (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
        (*env)->ReleaseStringUTFChars(env, jCwd, cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -1;
    }

    if (pid == 0) {
        /* Child process: async-signal-safe setup before execve */
        sigset_t signals_to_unblock;
        sigfillset(&signals_to_unblock);
        sigprocmask(SIG_UNBLOCK, &signals_to_unblock, NULL);

        signal(SIGCHLD, SIG_DFL);
        signal(SIGHUP, SIG_DFL);
        signal(SIGINT, SIG_DFL);
        signal(SIGQUIT, SIG_DFL);
        signal(SIGTERM, SIG_DFL);
        signal(SIGPIPE, SIG_DFL);

        close(ptm);

        if (setsid() < 0) {
            _exit(126);
        }

        int pts = open(devname, O_RDWR);
        if (pts < 0) {
            _exit(126);
        }

        ioctl(pts, TIOCSCTTY, 0);

        dup2(pts, STDIN_FILENO);
        dup2(pts, STDOUT_FILENO);
        dup2(pts, STDERR_FILENO);
        if (pts > STDERR_FILENO) {
            close(pts);
        }

        if (chdir(cwd) != 0) {
            /* Fall back to root if cwd is inaccessible */
            (void)chdir("/");
        }

        execve(cmd, argv, envp);
        _exit(127);
    }

    /* Parent process */
    (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
    (*env)->ReleaseStringUTFChars(env, jCwd, cwd);
    free_c_array(argv);
    free_c_array(envp);

    if (jPidOut != NULL) {
        jint jpid = (jint)pid;
        (*env)->SetIntArrayRegion(env, jPidOut, 0, 1, &jpid);
    }

    return (jint)ptm;
}

JNIEXPORT jint JNICALL
Java_com_antigravity_terminal_pty_NativePty_setPtyWindowSize(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jint rows,
    jint cols
) {
    (void)env;
    (void)thiz;
    if (fd < 0) return -1;
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    return ioctl((int)fd, TIOCSWINSZ, &ws);
}

JNIEXPORT jint JNICALL
Java_com_antigravity_terminal_pty_NativePty_readFd(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jbyteArray buffer
) {
    (void)thiz;
    if (fd < 0 || buffer == NULL) return -1;
    jsize cap = (*env)->GetArrayLength(env, buffer);
    if (cap <= 0) return 0;

    jbyte stack_buf[4096];
    jbyte *buf = cap <= (jsize)sizeof(stack_buf) ? stack_buf : (jbyte *)malloc((size_t)cap);
    if (!buf) return -1;

    ssize_t n;
    do {
        n = read((int)fd, buf, (size_t)cap);
    } while (n < 0 && errno == EINTR);

    if (n > 0) {
        (*env)->SetByteArrayRegion(env, buffer, 0, (jsize)n, buf);
    }

    if (buf != stack_buf) {
        free(buf);
    }

    if (n <= 0) {
        return -1;
    }
    return (jint)n;
}

JNIEXPORT jint JNICALL
Java_com_antigravity_terminal_pty_NativePty_writeFd(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jbyteArray data,
    jint len
) {
    (void)thiz;
    if (fd < 0 || data == NULL || len <= 0) return -1;
    jsize arr_len = (*env)->GetArrayLength(env, data);
    if (len > arr_len) len = arr_len;

    jbyte *buf = (*env)->GetByteArrayElements(env, data, NULL);
    if (!buf) return -1;

    ssize_t total = 0;
    while (total < len) {
        ssize_t written = write((int)fd, buf + total, (size_t)(len - total));
        if (written < 0) {
            if (errno == EINTR) continue;
            (*env)->ReleaseByteArrayElements(env, data, buf, JNI_ABORT);
            return -1;
        }
        total += written;
    }

    (*env)->ReleaseByteArrayElements(env, data, buf, JNI_ABORT);
    return (jint)total;
}

JNIEXPORT jint JNICALL
Java_com_antigravity_terminal_pty_NativePty_waitFor(
    JNIEnv *env,
    jobject thiz,
    jint pid
) {
    (void)env;
    (void)thiz;
    if (pid <= 0) return -1;
    int status = 0;
    pid_t ret;
    do {
        ret = waitpid((pid_t)pid, &status, 0);
    } while (ret < 0 && errno == EINTR);

    if (ret < 0) return -1;
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return 128 + WTERMSIG(status);
    return -1;
}

JNIEXPORT void JNICALL
Java_com_antigravity_terminal_pty_NativePty_killProcessGroup(
    JNIEnv *env,
    jobject thiz,
    jint pid,
    jint signalNum
) {
    (void)env;
    (void)thiz;
    if (pid <= 0) return;
    if (kill(-(pid_t)pid, (int)signalNum) != 0) {
        kill((pid_t)pid, (int)signalNum);
    }
}

JNIEXPORT void JNICALL
Java_com_antigravity_terminal_pty_NativePty_closeFd(
    JNIEnv *env,
    jobject thiz,
    jint fd
) {
    (void)env;
    (void)thiz;
    if (fd >= 0) {
        close((int)fd);
    }
}
