// For going through a program step by step: steps.js puts calls to codr::at in front of the statements.
#pragma once
#include <concepts>
#include <cstdio>
#include <cstring>
#include <exception>
#include <functional>
#include <memory>
#include <optional>
#include <ranges>
#include <sstream>
#include <string>
#include <string_view>
#include <tuple>
#include <type_traits>
#include <utility>
#include <variant>

extern "C" __attribute__((import_module("codr"), import_name("step"))) int codr_tell(const char* row, unsigned length);

namespace codr {
inline bool busy = false;

template <typename T> std::string show(const T& v, int depth);

template <typename T> constexpr std::string_view name_of() {
    std::string_view s = __PRETTY_FUNCTION__;
    s = s.substr(s.find("T = ") + 4);
    s = s.substr(0, s.find_last_of(']'));
    if (s.find("(lambda") != s.npos) return "a function";
    if (auto angle = s.find('<'); angle != s.npos) s = s.substr(0, angle);
    if (auto colons = s.rfind(':'); colons != s.npos) s = s.substr(colons + 1);
    return s;
}

template <typename T> concept own = requires(const T& t, std::string& s) { t.codr_fields(s, 0); };
template <typename T> concept named = std::is_enum_v<T> && requires(T t) { { codr_name(t) } -> std::convertible_to<const char*>; };
template <typename T> concept tuple_like = requires { std::tuple_size<T>::value; } && !std::ranges::range<T>;
template <typename T> concept smart = requires(const T& t) { typename T::element_type; { t.get() } -> std::convertible_to<const void*>; *t; };
template <typename T> concept map_like = requires { typename T::key_type; typename T::mapped_type; };
template <typename T> concept adapter = requires { typename T::container_type; } && requires(const T& t) { t.size(); };
template <typename T> concept streams = requires(std::ostream& o, const T& t) { o << t; };

template <typename A> struct Inside : A { static const auto& of(const A& a) { return a.*&Inside::c; } };

inline std::string quote(std::string_view s) { return "\"" + std::string(s.substr(0, 200)) + "\""; }

/** Whether something can be there at all: a wrong pointer shouldn't end the program here. */
inline bool there(const void* p, unsigned size) {
    unsigned long at = (unsigned long)p;
    return at > 1024 && at + size <= __builtin_wasm_memory_size(0) * 65536ul;
}

template <typename T> std::string number(T v) {
    std::ostringstream o;
    o << v;
    return o.str();
}

template <typename R> std::string list(const R& r, int depth) {
    std::string s = map_like<R> ? "{" : "[";
    int n = 0;
    for (const auto& x : r) {
        if (n == 30) { s += ", …"; break; }
        if (n++) s += ", ";
        if constexpr (map_like<R>) s += show(x.first, depth + 1) + ": " + show(x.second, depth + 1);
        else s += show(x, depth + 1);
    }
    return s + (map_like<R> ? "}" : "]");
}

template <typename T> std::string show(const T& v, int depth) {
    using U = std::remove_cv_t<T>;
    if (depth > 3) return "…";
    if constexpr (std::is_same_v<U, bool>) return v ? "true" : "false";
    else if constexpr (std::is_same_v<U, char>) return v == 0 ? "'\\0'" : std::string("'") + v + "'";
    else if constexpr (std::is_same_v<U, signed char> || std::is_same_v<U, unsigned char>) return std::to_string(int(v));
    else if constexpr (std::is_null_pointer_v<U>) return "nullptr";
    else if constexpr (std::is_same_v<U, wchar_t> || std::is_same_v<U, char8_t> || std::is_same_v<U, char16_t> || std::is_same_v<U, char32_t>) return std::to_string((unsigned long)v);
    else if constexpr (std::is_same_v<U, long double>) return number(double(v)); // printing a long one needs a library that isn't here
    else if constexpr (std::is_arithmetic_v<U>) return number(v);
    else if constexpr (std::is_enum_v<U>) {
        if constexpr (named<U>) if (const char* n = codr_name(v)) return n;
        return std::to_string((long long)v);
    }
    else if constexpr (std::is_array_v<U> && std::is_same_v<std::remove_cv_t<std::remove_extent_t<U>>, char>) return quote(std::string_view(v, ::strnlen(v, std::extent_v<U>)));
    else if constexpr (std::is_convertible_v<const T&, std::string_view> && !std::is_pointer_v<U>) return quote(v);
    else if constexpr (std::is_function_v<std::remove_pointer_t<U>> || std::is_member_pointer_v<U>) return "a function";
    else if constexpr (std::is_pointer_v<U>) {
        using P = std::remove_cv_t<std::remove_pointer_t<U>>;
        if (!v) return "nullptr";
        if constexpr (std::is_void_v<P>) return "a pointer";
        else if constexpr (std::is_same_v<P, char>) return there(v, 1) ? quote(std::string_view(v, ::strnlen(v, 60))) : "a pointer to nowhere";
        // what a pointer to a bigger thing points at may be gone already, and then reading it could go wrong
        else if constexpr (std::is_arithmetic_v<P>) return there(v, sizeof(P)) ? "→ " + show(*v, depth + 1) : "a pointer to nowhere";
        else return "→ " + std::string(name_of<P>());
    }
    else if constexpr (own<U>) {
        std::string s;
        if (depth < 3) v.codr_fields(s, depth + 1);
        return std::string(name_of<U>()) + "(" + s + ")";
    }
    else if constexpr (std::is_base_of_v<std::exception, U>) return std::string(name_of<U>()) + ": " + v.what();
    else if constexpr (smart<U>) return v ? "→ " + show(*v, depth + 1) : "nullptr";
    else if constexpr (requires { typename U::value_type; v.has_value(); *v; }) return v.has_value() ? show(*v, depth) : "nothing";
    else if constexpr (requires { v.index(); std::variant_size<U>::value; }) return v.valueless_by_exception() ? "nothing" : std::visit([&](const auto& x) { return show(x, depth); }, v);
    else if constexpr (std::is_same_v<U, std::monostate>) return "nothing";
    else if constexpr (tuple_like<U>) return std::apply([&](const auto&... x) { std::string s = "("; int n = 0; ((s += (n++ ? ", " : "") + show(x, depth + 1)), ...); return s + ")"; }, v);
    else if constexpr (adapter<U>) return list(Inside<U>::of(v), depth);
    else if constexpr (requires { v.load(); }) return show(v.load(), depth);
    else if constexpr (std::input_or_output_iterator<U>) return "an iterator";
    // a view could run the learner's own code to work out what's in it
    else if constexpr (std::ranges::view<U> && !std::ranges::contiguous_range<U>) return "a view";
    else if constexpr (std::ranges::input_range<const U> && requires { v.size(); v.begin(); }) return v.size() > 30 ? std::string(name_of<U>()) + " of " + std::to_string(v.size()) : list(v, depth);
    else if constexpr (std::is_array_v<U>) return list(v, depth);
    else if constexpr (requires { v.str(); }) return quote(v.str());
    else if constexpr (requires { v.target_type(); }) return "a function";
    else return std::string(name_of<U>());
}

template <typename T> void field(std::string& s, const char* name, const T& v, int depth) {
    if (!s.empty()) s += ", ";
    s += name;
    s += "=" + show(v, depth);
}

template <typename... T> void tell(int line, const char* where, const char* names, const T&... v) {
    if (busy) return; // for when showing something runs the learner's own code
    busy = true;
    std::fflush(stdout);
    std::string row = std::to_string(line) + "\t" + where;
    [[maybe_unused]] auto one = [&](const std::string& value) {
        row += '\t';
        while (*names && *names != ',') row += *names++;
        if (*names) names++;
        row += '\t';
        for (char c : value) row += c == '\n' ? "\\n" : c == '\t' || c == '\r' ? " " : std::string(1, c);
    };
    (one(show(v, 0)), ...);
    if (codr_tell(row.data(), unsigned(row.size()))) __builtin_trap(); // enough steps
    busy = false;
}
// a constexpr function can still be worked out by the compiler, and then there's nobody to tell
template <typename... T> constexpr void at(int line, const char* where, const char* names, const T&... v) { if (!__builtin_is_constant_evaluated()) tell(line, where, names, v...); }
template <typename... T> constexpr bool yes(int line, const char* where, const char* names, const T&... v) { at(line, where, names, v...); return true; }
}
