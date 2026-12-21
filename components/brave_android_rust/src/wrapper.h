#ifndef BRAVE_COMPONENTS_BRAVE_ANDROID_RUST_WRAPPER_H_
#define BRAVE_COMPONENTS_BRAVE_ANDROID_RUST_WRAPPER_H_

#include <string>

namespace brave_android_rust {
bool HasHiddenCharacters(const std::string& value);
std::string UnicodeEscape(const std::string& value);
}  // namespace brave_android_rust

#endif  // BRAVE_COMPONENTS_BRAVE_ANDROID_RUST_WRAPPER_H_
