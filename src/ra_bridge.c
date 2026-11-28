#include "ra_bridge.h"

#ifdef HAVE_RCHEEVOS
#include "rc_client.h"
#include <stdio.h>
#include <string.h>
#include <stdint.h>

extern uint8_t g_ram[];

static rc_client_t *g_rc_client = NULL;
static char g_ra_user[128] = {0};
static char g_ra_token[128] = {0};

static uint32_t ra_read_memory(uint32_t address, uint8_t *buffer, uint32_t num_bytes, rc_client_t *client)
{
    (void)client;
    if (address + num_bytes <= 0x20000) {
        memcpy(buffer, &g_ram[address], num_bytes);
        return num_bytes;
    }
    return 0;
}

static void ra_server_call(const rc_api_request_t *request, rc_client_server_callback_t callback, void *callback_data, rc_client_t *client)
{
    (void)request;
    (void)client;
    rc_api_server_response_t resp;
    memset(&resp, 0, sizeof(resp));
    resp.http_status_code = 0;
    callback(&resp, callback_data);
}

void LaRaSetCredentials(const char *user, const char *token)
{
    if (user) {
        snprintf(g_ra_user, sizeof(g_ra_user), "%s", user);
    }
    if (token) {
        snprintf(g_ra_token, sizeof(g_ra_token), "%s", token);
    }
    if (!g_rc_client) {
        g_rc_client = rc_client_create(ra_read_memory, ra_server_call);
    }
}

void LaRaTick(void)
{
    if (g_rc_client) {
        rc_client_do_frame(g_rc_client);
    }
}
#else
void LaRaSetCredentials(const char *user, const char *token)
{
    (void)user;
    (void)token;
}
void LaRaTick(void) {}
#endif
