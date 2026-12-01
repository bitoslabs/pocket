#ifndef POCKETZAP_FFI_H
#define POCKETZAP_FFI_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct PocketZapCore PocketZapCore;

PocketZapCore* pocketzap_core_new(const char* config_json);
void pocketzap_core_free(PocketZapCore* handle);
void pocketzap_string_free(char* ptr);

char* pocketzap_dashboard_snapshot(
    const PocketZapCore* handle,
    int64_t period_start_ms,
    int64_t period_end_ms
);

#ifdef __cplusplus
}
#endif

#endif /* POCKETZAP_FFI_H */
