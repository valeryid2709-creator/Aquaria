/*
Copyright (C) 2007, 2010 - Bit-Blot

This file is part of Aquaria.

Aquaria is free software; you can redistribute it and/or
modify it under the terms of the GNU General Public License
as published by the Free Software Foundation; either version 2
of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.

See the GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program; if not, write to the Free Software
Foundation, Inc., 59 Temple Place - Suite 330, Boston, MA  02111-1307, USA.
*/

#include "DSQ.h"

#ifdef __ANDROID__
#include <signal.h>
#include <fcntl.h>
#include <unistd.h>
#include <stdint.h>
#include <ucontext.h>
#include <sys/types.h>
#include <sys/syscall.h>
#include <unwind.h>

static void aquariaWriteHex(int fd, const char *label, uintptr_t value)
{
    char buffer[96];
    size_t p = 0;
    while (*label) buffer[p++] = *label++;
    buffer[p++] = '0';
    buffer[p++] = 'x';
    const char digits[] = "0123456789abcdef";
    bool started = false;
    for (int shift = (int)(sizeof(uintptr_t) * 8) - 4; shift >= 0; shift -= 4)
    {
        unsigned int digit = (unsigned int)((value >> shift) & 0xF);
        if (digit || started || shift == 0)
        {
            buffer[p++] = digits[digit];
            started = true;
        }
    }
    buffer[p++] = '\n';
    (void)write(fd, buffer, p);
}


static void aquariaAppendProcFile(int outFd, const char *path, const char *heading)
{
    int inFd = open(path, O_RDONLY);
    if (inFd < 0) return;
    size_t h = 0;
    while (heading[h]) ++h;
    (void)write(outFd, "\n--- ", 5);
    (void)write(outFd, heading, h);
    (void)write(outFd, " ---\n", 5);
    char chunk[2048];
    ssize_t count;
    while ((count = read(inFd, chunk, sizeof(chunk))) > 0)
        (void)write(outFd, chunk, (size_t)count);
    (void)write(outFd, "\n", 1);
    (void)close(inFd);
}

struct AquariaUnwindState { int fd; int count; };
static _Unwind_Reason_Code aquariaUnwindCallback(struct _Unwind_Context *context, void *argument)
{
    AquariaUnwindState *state = (AquariaUnwindState *)argument;
    uintptr_t address = (uintptr_t)_Unwind_GetIP(context);
    if (!address) return _URC_END_OF_STACK;
    aquariaWriteHex(state->fd, "BACKTRACE FRAME: ", address);
    if (++state->count >= 48) return _URC_END_OF_STACK;
    return _URC_NO_REASON;
}
static void aquariaWriteBacktrace(int fd)
{
    static const char heading[] = "\n=== NATIVE BACKTRACE (BEST EFFORT) ===\n";
    (void)write(fd, heading, sizeof(heading) - 1);
    AquariaUnwindState state = {fd, 0};
    (void)_Unwind_Backtrace(aquariaUnwindCallback, &state);
    aquariaWriteHex(fd, "Backtrace frames: ", (uintptr_t)state.count);
}
static void aquariaNativeCrashHandler(int sig, siginfo_t *info, void *context)
{
    int fd = open("debug.log", O_WRONLY | O_CREAT | O_APPEND, 0600);
    if (fd >= 0)
    {
        static const char header[] = "\n=== AQUARIA FATAL NATIVE CRASH ===\n";
        (void)write(fd, header, sizeof(header) - 1);
        const char *signalName = "UNKNOWN";
        switch (sig)
        {
            case SIGSEGV: signalName = "SIGSEGV"; break;
            case SIGABRT: signalName = "SIGABRT"; break;
            case SIGBUS: signalName = "SIGBUS"; break;
            case SIGILL: signalName = "SIGILL"; break;
            case SIGFPE: signalName = "SIGFPE"; break;
        }
        (void)write(fd, "Signal: ", 8);
        size_t n = 0; while (signalName[n]) ++n;
        (void)write(fd, signalName, n);
        (void)write(fd, "\n", 1);
        if (info)
        {
            aquariaWriteHex(fd, "Fault address: ", (uintptr_t)info->si_addr);
            aquariaWriteHex(fd, "Signal code: ", (uintptr_t)info->si_code);
            aquariaWriteHex(fd, "Signal errno: ", (uintptr_t)info->si_errno);
        }
        aquariaWriteHex(fd, "Process ID: ", (uintptr_t)getpid());
#ifdef SYS_gettid
        aquariaWriteHex(fd, "Thread ID: ", (uintptr_t)syscall(SYS_gettid));
#endif

        uintptr_t pc = 0, lr = 0, sp = 0;
        if (context)
        {
            ucontext_t *uc = (ucontext_t *)context;
#if defined(__aarch64__)
            pc = (uintptr_t)uc->uc_mcontext.pc;
            lr = (uintptr_t)uc->uc_mcontext.regs[30];
            sp = (uintptr_t)uc->uc_mcontext.sp;
#elif defined(__arm__)
            pc = (uintptr_t)uc->uc_mcontext.arm_pc;
            lr = (uintptr_t)uc->uc_mcontext.arm_lr;
            sp = (uintptr_t)uc->uc_mcontext.arm_sp;
#endif
        }
        aquariaWriteHex(fd, "PC: ", pc);
        aquariaWriteHex(fd, "LR: ", lr);
        aquariaWriteHex(fd, "SP: ", sp);
#if defined(__aarch64__)
        if (context) {
            ucontext_t *uc = (ucontext_t *)context;
            for (int i = 0; i < 31; ++i) {
                char label[8] = {'X', (char)('0' + (i / 10)), (char)('0' + (i % 10)), ':', ' ', 0};
                aquariaWriteHex(fd, label, (uintptr_t)uc->uc_mcontext.regs[i]);
            }
        }
#elif defined(__arm__)
        if (context) {
            ucontext_t *uc = (ucontext_t *)context;
            for (int i = 0; i < 16; ++i) {
                char label[8] = {'R', (char)('0' + (i / 10)), (char)('0' + (i % 10)), ':', ' ', 0};
                aquariaWriteHex(fd, label, (uintptr_t)uc->uc_mcontext.arm_r[i]);
            }
        }
#endif
        aquariaWriteBacktrace(fd);
        aquariaAppendProcFile(fd, "/proc/self/status", "PROCESS STATUS");
        aquariaAppendProcFile(fd, "/proc/self/maps", "PROCESS MEMORY MAPS");
        static const char footer[] = "=== END NATIVE CRASH ===\n";
        (void)write(fd, footer, sizeof(footer) - 1);
        (void)close(fd);
    }
    _exit(128 + sig);
}

static void aquariaWriteStartupMarker()
{
    int fd = open("debug.log", O_WRONLY | O_CREAT | O_APPEND, 0600);
    if (fd < 0) return;
    static const char header[] = "\\n=== AQUARIA NATIVE START ===\\n";
    (void)write(fd, header, sizeof(header) - 1);
    aquariaWriteHex(fd, "Process ID: ", (uintptr_t)getpid());
    (void)write(fd, "Build date: " __DATE__ " " __TIME__ "\\n", sizeof("Build date: " __DATE__ " " __TIME__ "\\n") - 1);
    (void)close(fd);
}
static void installAquariaCrashDiagnostics()
{
    struct sigaction action;
    action.sa_sigaction = aquariaNativeCrashHandler;
    sigemptyset(&action.sa_mask);
    action.sa_flags = SA_SIGINFO | SA_RESETHAND;
    sigaction(SIGSEGV, &action, 0);
    sigaction(SIGABRT, &action, 0);
    sigaction(SIGBUS, &action, 0);
    sigaction(SIGILL, &action, 0);
    sigaction(SIGFPE, &action, 0);
}
#endif



#ifdef BBGE_BUILD_WINDOWS
	#include <shellapi.h>
#endif


static void MakeRan(void)
{
#ifdef BBGE_BUILD_WINDOWS
    std::ofstream out("ran");
    if(out)
    {
        for (int i = 0; i < 32; i++)
            out << rand()%1000;
        out.close();
    }
#endif
}

static void StartAQConfig()
{
#if defined(BBGE_BUILD_WINDOWS)
    if (!exists("ran", false, true))
    {
        MakeRan();
        if(exists("AQConfig.exe", false, true))
        {
            ShellExecute(NULL, "open", "AQConfig.exe", NULL, NULL, SW_SHOWNORMAL);
            exit(0);
        }
    }
    remove("ran");
#endif
}

static void CheckConfig(void)
{
#ifdef BBGE_BUILD_WINDOWS
    bool hasCfg = exists("usersettings.xml", false, true);
    if(!hasCfg)
        StartAQConfig();
#endif
}


#if defined(BBGE_BUILD_WINDOWS) && !defined(BBGE_BUILD_SDL)
	int WINAPI WinMain(	HINSTANCE	hInstance,			// Instance
						HINSTANCE	hPrevInstance,		// Previous Instance
						LPSTR		lpCmdLine,			// Command Line Parameters
						int			nCmdShow)			// Window Show State
	{
		#ifdef _DEBUG
			_CrtSetDbgFlag ( _CRTDBG_ALLOC_MEM_DF | _CRTDBG_LEAK_CHECK_DF); 
			_CrtSetReportMode ( _CRT_ERROR, _CRTDBG_MODE_DEBUG);
		#endif

        std::string dsqParam = GetCommandLine();

#else

	extern "C" int main(int argc,char *argv[])
	{
		#ifdef __ANDROID__
		installAquariaCrashDiagnostics();
		aquariaWriteStartupMarker();
		#endif
		std::string dsqParam = ""; // fileSystem
		std::string extraDataDir = "";

		const char *envPath = 0;
#ifdef BBGE_BUILD_UNIX
		envPath = getenv("AQUARIA_DATA_PATH");
		if (envPath)
		{
			dsqParam = envPath;
		}
#endif
#ifdef AQUARIA_DEFAULT_DATA_DIR
		if(!envPath)
			dsqParam = AQUARIA_DEFAULT_DATA_DIR;
#endif
#ifdef AQUARIA_EXTRA_DATA_DIR
		extraDataDir = AQUARIA_EXTRA_DATA_DIR;
#endif

#endif

        CheckConfig();

        {
            DSQ dsql(dsqParam, extraDataDir);
            dsql.init();
            dsql.main();
            dsql.shutdown();
        }

        MakeRan();

		return (0);
	}

