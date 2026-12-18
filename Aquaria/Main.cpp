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
#include <dlfcn.h>

static uintptr_t aquariaModuleBase = 0;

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
        if (info) aquariaWriteHex(fd, "Fault address: ", (uintptr_t)info->si_addr);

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
        Dl_info pcInfo;
        if (pc != 0 && dladdr((void *)pc, &pcInfo) != 0)
        {
            if (pcInfo.dli_fname)
            {
                static const char moduleLabel[] = "PC module: ";
                (void)write(fd, moduleLabel, sizeof(moduleLabel) - 1);
                size_t len = 0; while (pcInfo.dli_fname[len]) ++len;
                (void)write(fd, pcInfo.dli_fname, len);
                (void)write(fd, "\n", 1);
            }
            if (pcInfo.dli_sname)
            {
                static const char symbolLabel[] = "PC symbol: ";
                (void)write(fd, symbolLabel, sizeof(symbolLabel) - 1);
                size_t len = 0; while (pcInfo.dli_sname[len]) ++len;
                (void)write(fd, pcInfo.dli_sname, len);
                (void)write(fd, "\n", 1);
            }
            if (pcInfo.dli_saddr)
                aquariaWriteHex(fd, "PC symbol offset: ", pc - (uintptr_t)pcInfo.dli_saddr);
            if (pcInfo.dli_fbase)
                aquariaWriteHex(fd, "PC module offset: ", pc - (uintptr_t)pcInfo.dli_fbase);
        }
        static const char footer[] = "=== END NATIVE CRASH ===\n";
        (void)write(fd, footer, sizeof(footer) - 1);
        (void)close(fd);
    }
    _exit(128 + sig);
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
        Dl_info moduleInfo;
        if (dladdr((void *)&main, &moduleInfo) != 0 && moduleInfo.dli_fbase != 0)
            aquariaModuleBase = (uintptr_t)moduleInfo.dli_fbase;
		installAquariaCrashDiagnostics();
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

