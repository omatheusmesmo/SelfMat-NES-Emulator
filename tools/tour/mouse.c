/*
 * A mouse for the desktop where the file explorer is recorded, which has no real one.
 *
 * Usage: mouse <width> <height>
 * It reads "to <x> <y> <milliseconds>" and "click" from the standard input.
 */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <wayland-client.h>
#include "virtual-pointer.h"

#define LEFT_BUTTON 272
#define STEP_MS 16
#define CLICK_MS 70

static struct wl_display *display;
static struct zwlr_virtual_pointer_manager_v1 *manager;
static struct zwlr_virtual_pointer_v1 *pointer;
static int width, height;

static uint32_t now(void)
{
    struct timespec time;
    clock_gettime(CLOCK_MONOTONIC, &time);
    return time.tv_sec * 1000 + time.tv_nsec / 1000000;
}

static void found(void *data, struct wl_registry *registry, uint32_t name, const char *interface, uint32_t version)
{
    if (strcmp(interface, zwlr_virtual_pointer_manager_v1_interface.name) == 0) {
        manager = wl_registry_bind(registry, name, &zwlr_virtual_pointer_manager_v1_interface, 1);
    }
}

static void removed(void *data, struct wl_registry *registry, uint32_t name)
{
}

static const struct wl_registry_listener listener = { found, removed };

static void send(int wait_ms)
{
    zwlr_virtual_pointer_v1_frame(pointer);
    wl_display_roundtrip(display);
    usleep(wait_ms * 1000);
}

static void move(double x, double y)
{
    zwlr_virtual_pointer_v1_motion_absolute(pointer, now(), x, y, width, height);
    send(STEP_MS);
}

static void button(int down)
{
    zwlr_virtual_pointer_v1_button(pointer, now(), LEFT_BUTTON, down);
    send(CLICK_MS);
}

int main(int count, char **arguments)
{
    if (count != 3) {
        fprintf(stderr, "Usage: %s <width> <height>\n", arguments[0]);
        return 1;
    }
    width = atoi(arguments[1]);
    height = atoi(arguments[2]);
    display = wl_display_connect(NULL);
    if (!display) {
        fprintf(stderr, "There is no Wayland desktop\n");
        return 1;
    }
    wl_registry_add_listener(wl_display_get_registry(display), &listener, NULL);
    wl_display_roundtrip(display);
    if (!manager) {
        fprintf(stderr, "This desktop does not accept virtual mice\n");
        return 1;
    }
    pointer = zwlr_virtual_pointer_manager_v1_create_virtual_pointer(manager, NULL);

    double x = width - 60, y = height - 60, to_x, to_y;
    int duration;
    char line[100];
    move(x, y);
    while (fgets(line, sizeof line, stdin)) {
        if (sscanf(line, "to %lf %lf %d", &to_x, &to_y, &duration) == 3) {
            int steps = duration / STEP_MS + 1;
            for (int i = 1; i <= steps; i++) {
                double part = (double) i / steps, eased = part * part * (3 - 2 * part);
                move(x + (to_x - x) * eased, y + (to_y - y) * eased);
            }
            x = to_x;
            y = to_y;
        } else if (strcmp(line, "click\n") == 0) {
            button(1);
            button(0);
        }
    }
    return 0;
}
