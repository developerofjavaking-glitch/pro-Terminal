#ifndef TERMINAL_PRO_PTY_NATIVE_H
#define TERMINAL_PRO_PTY_NATIVE_H

#include <sys/types.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/** Distinct sentinel returned by tp_pty_wait() when no_hang != 0 and child is still alive.
 *  Must stay in sync with NativeTerminalBridge.PTY_STILL_RUNNING (-10000). */
#define TP_PTY_STILL_RUNNING (-10000)

/**
 * Allocates a Linux pseudo-terminal (PTY) master/slave pair, forks a child process
 * attached to the slave PTY in a new session, applies the requested window size,
 * resets inherited signals, closes inherited extra descriptors, checks dup2/chdir,
 * and execs `cmd` with `argv` and `envp` inside `cwd`.
 *
 * Returns master fd (>= 0) on success and writes child PID into `*out_pid`.
 * Returns negative errno-style code on failure.
 */
int tp_pty_spawn(
    const char* cmd,
    const char* cwd,
    char* const argv[],
    char* const envp[],
    int rows,
    int cols,
    pid_t* out_pid
);

/** Updates terminal window dimensions (TIOCSWINSZ) on an open master PTY fd. */
int tp_pty_resize(int master_fd, int rows, int cols);

/** Toggles ECHO mode on an open PTY master fd (useful for password prompts). */
int tp_pty_set_echo(int master_fd, int enabled);

/** Sends a POSIX signal (e.g. SIGINT, SIGHUP, SIGTERM, SIGKILL, SIGTSTP) to the child process group. */
int tp_pty_signal(pid_t child_pid, int sig);

/** Reads up to `max_len` bytes from master PTY fd, retrying on EINTR. */
ssize_t tp_pty_read(int master_fd, uint8_t* buffer, size_t max_len);

/** Writes `len` bytes to master PTY fd, retrying on EINTR. */
ssize_t tp_pty_write(int master_fd, const uint8_t* buffer, size_t len);

/** Waits for child process exit. If `no_hang != 0`, returns TP_PTY_STILL_RUNNING while alive. */
int tp_pty_wait(pid_t child_pid, int no_hang);

/** Closes an open PTY master fd safely. */
int tp_pty_close(int master_fd);

#ifdef __cplusplus
}
#endif

#endif // TERMINAL_PRO_PTY_NATIVE_H
