#ifndef BRAVE_COMPONENTS_BRAVE_ANDROID_RUST_LIB_H_
#define BRAVE_COMPONENTS_BRAVE_ANDROID_RUST_LIB_H_

#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

bool brave_wallet_has_hidden_characters(const char* value);
char* brave_wallet_unicode_escape(const char* value);
void brave_android_rust_string_free(char* value);

#ifdef __cplusplus
}
#endif

#endif  // BRAVE_COMPONENTS_BRAVE_ANDROID_RUST_LIB_H_
