#define _GNU_SOURCE

#include "pty_native.h"

#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static void configure_pty_termios(int fd) {
    struct termios tio;
    if (tcgetattr(fd, &tio) == 0) {
#ifdef IUTF8
        tio.c_iflag |= IUTF8;
#endif
        tio.c_iflag &= ~(IXON | IXOFF | INLCR | IGNCR);
        tio.c_iflag |= ICRNL;
        tio.c_lflag |= (ICANON | ECHO | ECHOE | ECHOK | ECHOCTL | ISIG | IEXTEN);
        tio.c_oflag |= (OPOST | ONLCR);
        tio.c_cc[VINTR] = 0x03;  // ^C
        tio.c_cc[VEOF] = 0x04;   // ^D
        tio.c_cc[VKILL] = 0x15;  // ^U
        tio.c_cc[VWERASE] = 0x17; // ^W
        tio.c_cc[VSUSP] = 0x1a;  // ^Z
        tio.c_cc[VERASE] = 0x7f; // DEL
        tio.c_cc[VMIN] = 1;
        tio.c_cc[VTIME] = 0;
        tcsetattr(fd, TCSANOW, &tio);
    }
}

int tp_pty_spawn(
    const char* cmd,
    const char* cwd,
    char* const argv[],
    char* const envp[],
    int rows,
    int cols,
    pid_t* out_pid
) {
    if (cmd == NULL || argv == NULL || out_pid == NULL) {
        return -EINVAL;
    }

    int master_fd = posix_openpt(O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (master_fd < 0) {
        master_fd = posix_openpt(O_RDWR | O_NOCTTY);
        if (master_fd < 0) {
            return -errno;
        }
        fcntl(master_fd, F_SETFD, FD_CLOEXEC);
    }

    if (grantpt(master_fd) != 0 || unlockpt(master_fd) != 0) {
        int err = errno;
        close(master_fd);
        return -err;
    }

    char slave_name[128];
    if (ptsname_r(master_fd, slave_name, sizeof(slave_name)) != 0) {
        int err = errno;
        close(master_fd);
        return -err;
    }

    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    ioctl(master_fd, TIOCSWINSZ, &ws);

    pid_t pid = fork();
    if (pid < 0) {
        int err = errno;
        close(master_fd);
        return -err;
    }

    if (pid == 0) {
        // Restore default signal mask and handlers so interactive shells behave like Termux
        sigset_t empty_mask;
        sigemptyset(&empty_mask);
        sigprocmask(SIG_SETMASK, &empty_mask, NULL);

        signal(SIGINT, SIG_DFL);
        signal(SIGQUIT, SIG_DFL);
        signal(SIGTERM, SIG_DFL);
        signal(SIGHUP, SIG_DFL);
        signal(SIGPIPE, SIG_DFL);
        signal(SIGCHLD, SIG_DFL);
        signal(SIGTSTP, SIG_DFL);
        signal(SIGTTIN, SIG_DFL);
        signal(SIGTTOU, SIG_DFL);

        close(master_fd);

        if (setsid() < 0) {
            _exit(126);
        }

        int slave_fd = open(slave_name, O_RDWR | O_NOCTTY);
        if (slave_fd < 0) {
            _exit(126);
        }

#ifdef TIOCSCTTY
        ioctl(slave_fd, TIOCSCTTY, 0);
#endif
        configure_pty_termios(slave_fd);

        // Apply window dimensions directly on slave too for strict kernels
        ioctl(slave_fd, TIOCSWINSZ, &ws);

        dup2(slave_fd, STDIN_FILENO);
        dup2(slave_fd, STDOUT_FILENO);
        dup2(slave_fd, STDERR_FILENO);

        if (slave_fd > STDERR_FILENO) {
            close(slave_fd);
        }

        if (cwd != NULL && cwd[0] != '\0') {
            if (chdir(cwd) != 0) {
                // Fall back to parent working directory if unavailable
            }
        }

        if (envp != NULL) {
            execve(cmd, argv, envp);
        } else {
            execv(cmd, argv);
        }
        _exit(127);
    }

    *out_pid = pid;
    return master_fd;
}

int tp_pty_resize(int master_fd, int rows, int cols) {
    if (master_fd < 0) {
        return -EINVAL;
    }
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    if (ioctl(master_fd, TIOCSWINSZ, &ws) != 0) {
        return -errno;
    }
    return 0;
}

int tp_pty_set_echo(int master_fd, int enabled) {
    if (master_fd < 0) {
        return -EINVAL;
    }
    struct termios tio;
    if (tcgetattr(master_fd, &tio) != 0) {
        return -errno;
    }
    if (enabled) {
        tio.c_lflag |= (ECHO | ECHOE | ECHOK);
    } else {
        tio.c_lflag &= ~(ECHO | ECHOE | ECHOK);
    }
    if (tcsetattr(master_fd, TCSANOW, &tio) != 0) {
        return -errno;
    }
    return 0;
}

int tp_pty_signal(pid_t child_pid, int sig) {
    if (child_pid <= 0) {
        return -EINVAL;
    }
    if (kill(-child_pid, sig) != 0) {
        if (kill(child_pid, sig) != 0) {
            return -errno;
        }
    }
    return 0;
}

ssize_t tp_pty_read(int master_fd, uint8_t* buffer, size_t max_len) {
    if (master_fd < 0 || buffer == NULL || max_len == 0) {
        return -EINVAL;
    }
    ssize_t n;
    do {
        n = read(master_fd, buffer, max_len);
    } while (n < 0 && errno == EINTR);
    // EIO on Linux PTY master simply means the slave closed (EOF)
    if (n < 0 && errno == EIO) {
        return 0;
    }
    return n < 0 ? -errno : n;
}

ssize_t tp_pty_write(int master_fd, const uint8_t* buffer, size_t len) {
    if (master_fd < 0 || buffer == NULL) {
        return -EINVAL;
    }
    size_t written = 0;
    while (written < len) {
        ssize_t n = write(master_fd, buffer + written, len - written);
        if (n < 0) {
            if (errno == EINTR) continue;
            return written > 0 ? (ssize_t)written : -errno;
        }
        written += (size_t)n;
    }
    return (ssize_t)written;
}

int tp_pty_wait(pid_t child_pid, int no_hang) {
    if (child_pid <= 0) {
        return -EINVAL;
    }
    int status = 0;
    int options = no_hang ? WNOHANG : 0;
    pid_t res;
    do {
        res = waitpid(child_pid, &status, options);
    } while (res < 0 && errno == EINTR);

    if (res == 0) {
        return -2;
    }
    if (res < 0) {
        return -errno;
    }
    if (WIFEXITED(status)) {
        return WEXITSTATUS(status);
    }
    if (WIFSIGNALED(status)) {
        return 128 + WTERMSIG(status);
    }
    return 0;
}

int tp_pty_close(int master_fd) {
    if (master_fd < 0) {
        return 0;
    }
    return close(master_fd) == 0 ? 0 : -errno;
}
