#ifndef POCKETZAP_FFI_H
#define POCKETZAP_FFI_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct PocketZapCore PocketZapCore;

/* ABI version. Bumped whenever the JSON contract changes incompatibly. */
uint32_t pocketzap_abi_version(void);

/* Create a core handle from a JSON config:
 *   {"dbPath":"/path/pocketzap.db","relayUrls":["wss://relay.damus.io"]}
 * Returns NULL on failure. */
PocketZapCore* pocketzap_core_new(const char* config_json);

/* Destroy a core handle. */
void pocketzap_core_free(PocketZapCore* handle);

/* Release a string returned by any function in this header. */
void pocketzap_string_free(char* ptr);

/* Convenience dashboard snapshot (period in Unix milliseconds). */
char* pocketzap_dashboard_snapshot(
    const PocketZapCore* handle,
    int64_t period_start_ms,
    int64_t period_end_ms
);

/* Universal JSON dispatcher covering every feature:
 *   request:  {"method":"transactions.upsert","params":{...}}
 *   response: {"ok":true,"data":...} | {"ok":false,"error":"..."}
 */
char* pocketzap_invoke(const PocketZapCore* handle, const char* request_json);

#ifdef __cplusplus
}
#endif

#endif /* POCKETZAP_FFI_H */
