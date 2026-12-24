// Everything in the standard library is compiled ahead of time, so leaving out an #include would go unnoticed here
// and fail everywhere else. This finds the ones that are missing.
const NEEDS = [
  ["iostream", "cout cin cerr clog endl", ["ostream", "istream", "print"]],
  ["vector", "vector"], ["map", "map multimap"], ["set", "set multiset"], ["unordered_map", "unordered_map"], ["unordered_set", "unordered_set"],
  ["string", "string to_string stoi stod getline", ["iostream", "sstream", "fstream", "print", "format"]],
  ["array", "array"], ["deque", "deque"], ["list", "list"], ["forward_list", "forward_list"], ["stack", "stack"], ["queue", "queue priority_queue"],
  ["memory", "unique_ptr shared_ptr weak_ptr make_unique make_shared"], ["functional", "function bind hash plus greater less", ["algorithm", "map", "set", "queue", "memory"]],
  ["algorithm", "sort stable_sort find find_if count_if reverse transform for_each binary_search remove_if max_element min_element any_of all_of none_of copy_if unique"],
  ["numeric", "accumulate iota reduce partial_sum gcd lcm"], ["optional", "optional nullopt"], ["variant", "variant visit get_if holds_alternative"], ["any", "any any_cast"],
  ["tuple", "tuple tie make_tuple", ["map", "functional", "memory"]], ["sstream", "stringstream ostringstream istringstream"], ["fstream", "ifstream ofstream fstream"],
  ["iomanip", "setw setprecision setfill"], ["format", "format", ["print"]], ["print", "print println"], ["ranges", "views", ["algorithm"]],
  ["random", "mt19937 random_device uniform_int_distribution uniform_real_distribution normal_distribution"], ["chrono", "chrono"], ["regex", "regex smatch regex_search regex_replace"],
  ["filesystem", "filesystem"], ["span", "span"], ["bitset", "bitset"], ["complex", "complex"], ["expected", "expected unexpected"], ["cmath", "sqrt pow floor ceil sin cos"],
  ["thread", "thread this_thread"], ["mutex", "mutex lock_guard unique_lock scoped_lock"], ["atomic", "atomic"], ["future", "async future promise"], ["condition_variable", "condition_variable"],
  ["stdexcept", "runtime_error invalid_argument out_of_range logic_error", ["iostream", "string", "vector"]], ["string_view", "string_view", ["string", "iostream", "print", "format"]],
];

export function missing(code) {
  const plain = code.replace(/\/\*[\s\S]*?\*\//g, (c) => c.replace(/[^\n]/g, " ")).replace(/\/\/.*/g, "")
    .replace(/"(?:[^"\\\n]|\\.)*"/g, (s) => /[^\w./]/.test(s.slice(1, -1)) ? '""' : s);
  const has = new Set([...plain.matchAll(/^\s*#\s*include\s*[<"]([^>"]+)[>"]/gm)].map((m) => m[1]));
  if (has.has("bits/stdc++.h")) return null;
  const said = new Set(), out = [];
  for (const m of plain.matchAll(/\bstd\s*::\s*(?:ranges\s*::\s*)?(\w+)/g)) {
    for (const [header, names, others] of NEEDS) {
      if (said.has(header) || !names.split(" ").includes(m[1]) || has.has(header) || others?.some((o) => has.has(o))) continue;
      said.add(header);
      const line = plain.slice(0, m.index).split("\n").length;
      const column = m.index - plain.lastIndexOf("\n", m.index - 1);
      out.push(`main.cpp:${line}:${column}: error: std::${m[1]} needs #include <${header}> at the top\n${String(line).padStart(5)} | ${code.split("\n")[line - 1]}\n`);
    }
  }
  return out.length ? out.join("") : null;
}
