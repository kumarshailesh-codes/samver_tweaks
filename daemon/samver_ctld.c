#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <unistd.h>

#define SOCK_PATH "/dev/socket/samver_ctl"
#define ALLOWED_PKG "com.samver.tweaks"
#define MAX_CMD 8192
#define MAX_OUT 65536
#define MAX_OTA_BYTES (24 * 1024 * 1024)

static ssize_t read_full(int fd, void *buf, size_t len) {
    size_t got = 0;
    unsigned char *p = (unsigned char *)buf;
    while (got < len) {
        ssize_t r = read(fd, p + got, len - got);
        if (r < 0) {
            if (errno == EINTR) continue;
            return -1;
        }
        if (r == 0) break;
        got += (size_t)r;
    }
    return (ssize_t)got;
}

static void handle_ota_install(int cfd, size_t apk_len, const char *pre, size_t pre_len) {
    if (apk_len == 0 || apk_len > MAX_OTA_BYTES || pre_len > apk_len) {
        const char *e = "ERR:2\ninvalid ota size\n";
        (void)write(cfd, e, strlen(e));
        return;
    }
    unsigned char *buf = malloc(apk_len);
    if (!buf) {
        const char *e = "ERR:3\noom\n";
        (void)write(cfd, e, strlen(e));
        return;
    }
    if (pre_len > 0) memcpy(buf, pre, pre_len);
    ssize_t rest = read_full(cfd, buf + pre_len, apk_len - pre_len);
    if (rest < 0 || (size_t)rest != (apk_len - pre_len)) {
        free(buf);
        const char *e = "ERR:4\ntruncated ota stream\n";
        (void)write(cfd, e, strlen(e));
        return;
    }

    int in_pipe[2], out_pipe[2];
    if (pipe(in_pipe) != 0 || pipe(out_pipe) != 0) {
        free(buf);
        const char *e = "ERR:5\npipe failed\n";
        (void)write(cfd, e, strlen(e));
        return;
    }

    pid_t pm_pid = fork();
    if (pm_pid == 0) {
        char sz_str[32];
        snprintf(sz_str, sizeof(sz_str), "%zu", apk_len);
        dup2(in_pipe[0], STDIN_FILENO);
        dup2(out_pipe[1], STDOUT_FILENO);
        dup2(out_pipe[1], STDERR_FILENO);
        close(in_pipe[0]); close(in_pipe[1]);
        close(out_pipe[0]); close(out_pipe[1]);
        execl("/system/bin/pm", "pm", "install", "-r", "-d", "-S", sz_str, (char *)NULL);
        _exit(127);
    }
    close(in_pipe[0]);
    close(out_pipe[1]);

    pid_t wr_pid = fork();
    if (wr_pid == 0) {
        close(out_pipe[0]);
        size_t off = 0;
        while (off < apk_len) {
            ssize_t w = write(in_pipe[1], buf + off, apk_len - off);
            if (w <= 0) {
                if (w < 0 && errno == EINTR) continue;
                break;
            }
            off += (size_t)w;
        }
        close(in_pipe[1]);
        _exit(0);
    }
    close(in_pipe[1]);
    free(buf);

    char out[4096];
    size_t total = 0;
    ssize_t r;
    while (total < sizeof(out) - 1 && (r = read(out_pipe[0], out + total, sizeof(out) - 1 - total)) > 0) {
        total += (size_t)r;
    }
    out[total] = '\0';
    close(out_pipe[0]);

    int st_pm = 0, st_wr = 0;
    if (wr_pid > 0) (void)waitpid(wr_pid, &st_wr, 0);
    if (pm_pid > 0) (void)waitpid(pm_pid, &st_pm, 0);
    int code = (pm_pid > 0 && WIFEXITED(st_pm)) ? WEXITSTATUS(st_pm) : 1;
    char hdr[32];
    snprintf(hdr, sizeof(hdr), "%s:%d\n", code == 0 ? "OK" : "ERR", code);
    (void)write(cfd, hdr, strlen(hdr));
    if (total > 0) (void)write(cfd, out, total);
}

static uid_t get_allowed_uid(void) {
    FILE *f = fopen("/data/system/packages.list", "r");
    if (!f) return (uid_t)-1;
    char line[512];
    uid_t uid = (uid_t)-1;
    while (fgets(line, sizeof(line), f)) {
        char pkg[256];
        unsigned int u = 0;
        if (sscanf(line, "%255s %u", pkg, &u) == 2 && strcmp(pkg, ALLOWED_PKG) == 0) {
            uid = (uid_t)u;
            break;
        }
    }
    fclose(f);
    return uid;
}

static void handle_client(int cfd) {
    struct ucred cred;
    socklen_t len = sizeof(cred);
    if (getsockopt(cfd, SOL_SOCKET, SO_PEERCRED, &cred, &len) != 0) {
        close(cfd);
        return;
    }
    uid_t allowed = get_allowed_uid();
    if (cred.uid != 0 && cred.uid != 2000 && (allowed == (uid_t)-1 || cred.uid != allowed)) {
        const char *deny = "ERR:1\npermission denied\n";
        (void)write(cfd, deny, strlen(deny));
        close(cfd);
        return;
    }

    char cmd[MAX_CMD];
    ssize_t n = read(cfd, cmd, sizeof(cmd) - 1);
    if (n <= 0) {
        close(cfd);
        return;
    }
    cmd[n] = '\0';

    /* Binary APK streaming install: "OTA_INSTALL <len>\n<raw bytes>" */
    if (strncmp(cmd, "OTA_INSTALL ", 12) == 0) {
        char *nl = memchr(cmd, '\n', (size_t)n);
        if (nl) {
            *nl = '\0';
            char *endp = NULL;
            unsigned long long sz = strtoull(cmd + 12, &endp, 10);
            if (endp && (*endp == '\0' || *endp == '\r') && sz > 0) {
                size_t hdr_len = (size_t)(nl - cmd) + 1;
                handle_ota_install(cfd, (size_t)sz, nl + 1, (size_t)n - hdr_len);
                close(cfd);
                return;
            }
        }
        const char *e = "ERR:2\nbad ota header\n";
        (void)write(cfd, e, strlen(e));
        close(cfd);
        return;
    }

    while (n > 0 && (cmd[n - 1] == '\n' || cmd[n - 1] == '\r')) {
        cmd[--n] = '\0';
    }
    if (strcmp(cmd, "PING") == 0) {
        const char *pong = "OK:0\nROOT_OK\n";
        (void)write(cfd, pong, strlen(pong));
        close(cfd);
        return;
    }

    char full[MAX_CMD + 64];
    snprintf(full, sizeof(full), "PATH=/system/bin:/system/xbin:/vendor/bin %s 2>&1", cmd);
    FILE *fp = popen(full, "r");
    if (!fp) {
        const char *e = "ERR:1\npopen failed\n";
        (void)write(cfd, e, strlen(e));
        close(cfd);
        return;
    }
    char *out = malloc(MAX_OUT);
    size_t total = 0;
    if (out) {
        size_t r;
        while (total < MAX_OUT - 1 && (r = fread(out + total, 1, MAX_OUT - 1 - total, fp)) > 0) {
            total += r;
        }
        out[total] = '\0';
    }
    int status = pclose(fp);
    int code = WIFEXITED(status) ? WEXITSTATUS(status) : 1;
    char hdr[32];
    snprintf(hdr, sizeof(hdr), "%s:%d\n", code == 0 ? "OK" : "ERR", code);
    (void)write(cfd, hdr, strlen(hdr));
    if (out && total > 0) {
        (void)write(cfd, out, total);
    }
    free(out);
    close(cfd);
}

int main(int argc, char **argv) {
    const char *sock_path = (argc > 1) ? argv[1] : SOCK_PATH;
    signal(SIGPIPE, SIG_IGN);
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_handler = SIG_IGN;
    sa.sa_flags = SA_NOCLDWAIT | SA_RESTART;
    sigaction(SIGCHLD, &sa, NULL);

    unlink(sock_path);
    int sfd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (sfd < 0) return 1;

    struct sockaddr_un addr;
    memset(&addr, 0, sizeof(addr));
    addr.sun_family = AF_UNIX;
    strncpy(addr.sun_path, sock_path, sizeof(addr.sun_path) - 1);

    if (bind(sfd, (struct sockaddr *)&addr, sizeof(addr)) != 0) {
        close(sfd);
        return 2;
    }
    chmod(sock_path, 0666);
    if (listen(sfd, 16) != 0) {
        close(sfd);
        return 3;
    }

    for (;;) {
        while (waitpid(-1, NULL, WNOHANG) > 0) {}
        int cfd = accept(sfd, NULL, NULL);
        if (cfd < 0) {
            if (errno == EINTR) continue;
            usleep(10000);
            continue;
        }
        pid_t pid = fork();
        if (pid == 0) {
            close(sfd);
            signal(SIGCHLD, SIG_DFL);
            handle_client(cfd);
            _exit(0);
        }
        close(cfd);
    }
    return 0;
}
