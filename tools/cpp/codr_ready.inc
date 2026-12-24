// Slow-to-compile insides of std::format, std::print and std::regex: compiled once in wrap.cpp, only named in all.hpp.
#define CODR_OUT std::back_insert_iterator<std::__format::__output_buffer<char>>
CODR_READY CODR_OUT std::__vformat_to<CODR_OUT, char, CODR_OUT>(CODR_OUT, std::basic_string_view<char>, std::basic_format_args<std::basic_format_context<CODR_OUT, char>>);
CODR_READY std::optional<std::string> std::__format::__try_constant_folding<char>(std::basic_string_view<char>, std::basic_format_args<std::basic_format_context<CODR_OUT, char>>);
CODR_READY class std::basic_regex<char>;
CODR_READY const char* std::basic_regex<char>::__parse<const char*>(const char*, const char*);
#undef CODR_OUT
