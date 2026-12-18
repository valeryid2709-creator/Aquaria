#include "minihttp.h"
#include "DSQ.h"
#include "Network.h"
#include "ByteBuffer.h"
//#include "VFSTools.h"
#include "MT.h"
#include <map>
#include <set>
#include <cassert>
#include <atomic>
#include "SDL.h"

using namespace minihttp;

namespace Network {

struct RequestDataHolder
{
	RequestDataHolder() {}
	RequestDataHolder(RequestData *rq) : rq(rq), recvd(rq->_th_recvd), total(rq->_th_total)
	{
		if(rq->_th_aborted || rq->fail)
			ev = NE_ABORT;
		else if(rq->_th_finished)
			ev = NE_FINISH;
		else
			ev = NE_UPDATE;
	}
	RequestData *rq;
	NetEvent ev;
	size_t recvd;
	size_t total;
};

// Stores requests which have something interesting
static LockedQueue<RequestDataHolder> notifyRequests;


class HttpDumpSocket : public HttpSocket
{
public:

	virtual ~HttpDumpSocket() {}

protected:
	virtual void _OnClose()
	{
		//puts("_OnClose()");
		minihttp::HttpSocket::_OnClose();

		const Request& r = GetCurrentRequest();
		RequestData *data = (RequestData*)(r.user);
		if(!data->_th_finished)
		{
			data->_th_aborted = true;
			notifyRequests.push(RequestDataHolder(data));
		}
	}
	virtual void _OnOpen()
	{
		//puts("_OnOpen()");
		minihttp::HttpSocket::_OnOpen();

		const Request& r = GetCurrentRequest();
		// TODO ??
	}

	virtual void _OnRequestDone()
	{
		const Request& r = GetCurrentRequest();
		RequestData *data = (RequestData*)(r.user);
		//printf("_OnRequestDone(): %s\n", r.resource.c_str());
		if(data->fp)
		{
			if (fclose(data->fp) != 0)
			{
				perror("SOCKET: Failed to flush downloaded file");
				data->fail = true;
			}
			data->fp = NULL;
		}
		const bool httpSuccess = (GetStatusCode() == minihttp::HTTP_OK);
		if (!data->fail && httpSuccess && data->tempFilename != data->finalFilename)
		{
			if(rename(data->tempFilename.c_str(), data->finalFilename.c_str()))
			{
				perror("SOCKET: _OnRequestDone() failed to rename file");
				data->fail = true;
			}
		}
		else if ((!httpSuccess || data->fail)
		         && data->tempFilename != data->finalFilename)
		{
			// Never delete a pre-existing destination if temp and final paths
			// were configured to be the same.
			remove(data->tempFilename.c_str());
		}
		data->_th_finished = true;
		data->_th_aborted = (!httpSuccess || data->fail);
		notifyRequests.push(RequestDataHolder(data));
	}

	virtual void _OnRecv(char *buf, unsigned int size)
	{
		if(!size)
			return;
		/*if(GetStatusCode() != minihttp::HTTP_OK)
		{
			printf("NETWORK: Got %u bytes with status code %u", size, GetStatusCode());
			return;
		}*/
		const Request& r = GetCurrentRequest();
		RequestData *data = (RequestData*)(r.user);
		if (data->fail)
			return;
		if (!data->fp)
		{
			data->fp = fopen(data->tempFilename.c_str(), "wb");
			if (!data->fp)
			{
				fprintf(stderr, "SOCKET: Failed to open download file for writing: %s\n",
				        data->tempFilename.c_str());
				data->fail = true;
				data->_th_aborted = true;
				// Let _OnRequestDone/_OnClose publish the single terminal event.
				return;
			}
		}
		const size_t written = fwrite(buf, 1, size, data->fp);
		if (written != size)
		{
			fprintf(stderr, "SOCKET: Short write while saving download: %s\n",
			        data->tempFilename.c_str());
			data->fail = true;
			data->_th_aborted = true;
			fclose(data->fp);
			data->fp = NULL;
			remove(data->tempFilename.c_str());
			// The socket completion/close callback publishes the terminal event.
			return;
		}
		data->_th_recvd += size;
		data->_th_total = GetContentLen(); // 0 if chunked transfer encoding is used.
		notifyRequests.push(RequestDataHolder(data));
	}
};

// for first-time init, and signal to shut down worker thread
static std::atomic<bool> netUp(false);
static std::atomic<int> netInitStatus(0);

// Used when sending a HTTP request
static std::string userAgent;

// socket updater thread
static SDL_Thread *worker = NULL;

// Request Queue (filled by download(), emptied by the worker thread)
static LockedQueue<RequestData*> RQ;

static int _NetworkWorkerThread(void *); // pre-decl

static bool init()
{
	if(worker)
		return netUp.load();

	puts("NETWORK: Init");

	std::ostringstream os;
	os << "Aquaria";
#ifdef AQUARIA_DEMO
	os << " Demo";
#endif
	os << " v" << VERSION_MAJOR << "." << VERSION_MINOR << "." << VERSION_REVISION;
#ifdef AQUARIA_CUSTOM_BUILD_ID
	os << AQUARIA_CUSTOM_BUILD_ID;
#endif
#ifdef AQUARIA_OVERRIDE_VERSION_STRING
	os << "|" << AQUARIA_OVERRIDE_VERSION_STRING;
#endif

	const char *loc = getUsedLocale();
	if(*loc)
		os << "; Locale=" << loc;

	userAgent = os.str();

	if(!worker)
	{
		netInitStatus.store(0);
		netUp.store(true);
#ifdef BBGE_BUILD_SDL2
		worker = SDL_CreateThread(_NetworkWorkerThread, "network", NULL);
#else
		worker = SDL_CreateThread(_NetworkWorkerThread, NULL);
#endif
		if (!worker)
		{
			netUp.store(false);
			fprintf(stderr, "NETWORK: Failed to create worker thread\n");
			return false;
		}
		// Wait until the worker has initialized its networking backend before
		// allowing download() to enqueue a request.
		while (netInitStatus.load() == 0)
			SDL_Delay(1);
		if (netInitStatus.load() < 0)
		{
			SDL_WaitThread(worker, NULL);
			worker = NULL;
			return false;
		}
	}
	return true;
}

void shutdown()
{
	if(worker)
	{
		netUp.store(false);
		puts("NETWORK: Waiting for thread to exit...");
		SDL_WaitThread(worker, NULL);
		worker = NULL;
	}
}

// stores all sockets currently in use
// Accessed by worker thread ONLY!
static minihttp::SocketSet sockets;


static HttpDumpSocket *th_CreateSocket()
{
	HttpDumpSocket *sock = new HttpDumpSocket;
	sock->SetAlwaysHandle(false); // only handle incoming data on success
	sock->SetBufsizeIn(1024 * 16);
	sock->SetKeepAlive(0);
	sock->SetNonBlocking(true);
	sock->SetUserAgent(userAgent);
	sock->SetFollowRedirect(true);
	sockets.add(sock, true);
	return sock;
}


// must only be run by _NetworkWorkerThread
static bool th_DoSendRequest(RequestData *rq)
{
	Request get;
	if (!SplitURI(rq->url, get.host, get.resource, get.port))
	{
		fprintf(stderr, "NETWORK: Invalid or unsupported URL: %s\\n", rq->url.c_str());
		rq->fail = true;
		rq->_th_aborted = true;
		notifyRequests.push(RequestDataHolder(rq));
		return false;
	}
	if(get.port < 0)
		get.port = 80;

	std::ostringstream hostdesc;
	hostdesc << get.host << ':' << get.port;

	HttpDumpSocket *sock = th_CreateSocket();

	get.user = rq;
	return sock->SendGet(get, false);
}

static int _NetworkWorkerThread(void *)
{
	// Init & shutdown networking from the same thread.
	// I vaguely remember this could cause trouble on win32 otherwise. -- fg
	if(!InitNetwork())
	{
		netInitStatus.store(-1);
		netUp.store(false);
		fprintf(stderr, "NETWORK: Failed to init network\\n");
		RequestData *pending = NULL;
		while (RQ.pop(pending))
		{
			pending->fail = true;
			pending->_th_aborted = true;
			notifyRequests.push(RequestDataHolder(pending));
		}
		return -1;
	}
	netInitStatus.store(1);
	RequestData *rq;
	while(netUp.load())
	{
		while(RQ.pop(rq))
		{
			if(!th_DoSendRequest(rq))
			{
				rq->_th_aborted = true;
				notifyRequests.push(RequestDataHolder(rq));
			}
		}
		while(sockets.update()) {}
		SDL_Delay(10);
	}
	puts("Network worker thread exiting");
	StopNetwork();
	return 0;
}

void download(RequestData *rq)
{
	if (!init())
	{
		rq->fail = true;
		rq->_th_aborted = true;
		notifyRequests.push(RequestDataHolder(rq));
		return;
	}
	RQ.push(rq);
}

void update()
{
	RequestDataHolder h;
	while(notifyRequests.pop(h))
		h.rq->notify(h.ev, h.recvd, h.total);
}


} // namespace Network
