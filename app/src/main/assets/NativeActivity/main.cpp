#include <android/native_activity.h>
#include <android/input.h>
#include <android/log.h>
#include <android/looper.h>
#include <pthread.h>
#include <unistd.h>

#define LOG_TAG "NAExample"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOOPER_ID_INPUT 1

struct Engine {
    ANativeActivity *activity;
    AInputQueue *queue;
    ANativeWindow *window;
    pthread_mutex_t mux;
    bool running;
    bool hasFocus;
};

static Engine gEngine;

static void drawFrame() {
    auto win = gEngine.window;
    if (!win) return;

    ANativeWindow_Buffer buf;
    if (ANativeWindow_lock(win, &buf, nullptr) < 0)
        return;

    auto pixels = (uint32_t*)buf.bits;
    for (int y = 0; y < buf.height; ++y) {
        for (int x = 0; x < buf.width; ++x) {
            pixels[y * buf.stride + x] = 0xFF202020;
        }
    }

    ANativeWindow_unlockAndPost(win);
}

static int handleInput(int fd, int events, Engine *engine) {
    AInputQueue *queue;
    if (!engine || !(queue=engine->queue)) return 0;

    AInputEvent *event = nullptr;
    while (AInputQueue_getEvent(queue, &event) >= 0) {
        if (AInputQueue_preDispatchEvent(queue, event))
            continue;

        int32_t type = AInputEvent_getType(event);

        if (type == AINPUT_EVENT_TYPE_MOTION) {
            int32_t action = AMotionEvent_getAction(event) & AMOTION_EVENT_ACTION_MASK;
            float x = AMotionEvent_getX(event, 0);
            float y = AMotionEvent_getY(event, 0);
            LOGI("Touch action=%d at (%.1f, %.1f)", action, x, y);
            // process motion event
        } else if (type == AINPUT_EVENT_TYPE_KEY) {
            int32_t keyCode = AKeyEvent_getKeyCode(event);
            LOGI("Key code=%d", keyCode);
            // process key event
        }

        AInputQueue_finishEvent(queue, event, 1);
    }
    return 1;
}

static void onNativeWindowCreated(ANativeActivity *activity, ANativeWindow *window) {
    gEngine.window = window;
    ANativeWindow_setBuffersGeometry(window, 0, 0, WINDOW_FORMAT_RGBA_8888);
    LOGI("Window created: %dx%d", ANativeWindow_getWidth(window), ANativeWindow_getHeight(window));
    drawFrame();
}

static void onNativeWindowResized(ANativeActivity *activity, ANativeWindow *window) {
    drawFrame();
}

static void onNativeWindowDestroyed(ANativeActivity *activity, ANativeWindow *window) {
    gEngine.window = nullptr;
    LOGI("Window destroyed");
}

static void onWindowFocusChanged(ANativeActivity *activity, int hasFocus) {
    gEngine.hasFocus = (hasFocus != 0);
    if (gEngine.hasFocus && gEngine.window) {
        drawFrame();
    }
}

static void onInputQueueCreated(ANativeActivity *activity, AInputQueue *queue) {
    gEngine.queue = queue;
    pthread_mutex_unlock(&gEngine.mux);
}

static void onInputQueueDestroyed(ANativeActivity *activity, AInputQueue *queue) {
    AInputQueue_detachLooper(queue);
    gEngine.queue = nullptr;
}

static void onDestroy(ANativeActivity *activity) {
    gEngine.running = false;
}

static void* eventLoop(Engine* engine) {
    auto* looper = ALooper_prepare(0);

    pthread_mutex_lock(&engine->mux);
    AInputQueue_attachLooper(engine->queue, looper, LOOPER_ID_INPUT, (ALooper_callbackFunc)handleInput, engine);
    pthread_mutex_unlock(&engine->mux);

    while (engine->running) {
        int events;
        void *data;
        int ident = ALooper_pollOnce(-1, nullptr, &events, &data);
        if (ident == ALOOPER_POLL_ERROR) break;
    }
    return nullptr;
}

__attribute__((visibility("default")))
extern "C" void ANativeActivity_onCreate(ANativeActivity *activity, void *savedState, size_t savedStateSize) {
    gEngine.activity = activity;
    gEngine.queue = nullptr;
    gEngine.window = nullptr;
    gEngine.mux = PTHREAD_MUTEX_INITIALIZER;
    gEngine.running = true;
    gEngine.hasFocus = false;
    pthread_mutex_lock(&gEngine.mux);

#define SET(f) activity->callbacks->f = f
    SET(onDestroy);
    SET(onWindowFocusChanged);
    SET(onNativeWindowCreated);
    SET(onNativeWindowResized);
    SET(onNativeWindowDestroyed);
    SET(onInputQueueCreated);
    SET(onInputQueueDestroyed);
#undef SET

    pthread_t thread;
    pthread_create(&thread, nullptr, (void*(*)(void*))eventLoop, &gEngine);
    pthread_detach(thread);
}
