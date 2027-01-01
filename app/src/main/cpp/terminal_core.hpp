#ifndef TERMINAL_PRO_CORE_HPP
#define TERMINAL_PRO_CORE_HPP

#include <string>
#include <string_view>

namespace terminalpro {

/** Returns the native C11/C++17 engine version banner with active ABI info. */
std::string engine_version_string();

/** High-speed ANSI CSI/OSC escape sequence stripper written in C++17. */
std::string strip_ansi_sequences(std::string_view input);

/**
 * Checks whether a raw text buffer contains hardcoded legacy Termux prefix paths
 * (`/data/data/com.termux/files/` or `/data/user/0/com.termux/files/`).
 */
bool contains_legacy_termux_prefix(std::string_view input);

} // namespace terminalpro

#endif // TERMINAL_PRO_CORE_HPP
