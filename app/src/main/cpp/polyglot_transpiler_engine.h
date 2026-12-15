#pragma once

// ==============================================================================
// KIZUNA v3.2 — polyglot_transpiler_engine.h
// Tree-sitter AST Dependency Extractor, Cross-Language Porting Chunker
// & Live SELF_HARNESS AST Documentation Auto-Indexer
// ==============================================================================

#include <string>
#include <vector>

namespace kizuna::polyglot {

struct SourceSymbol {
    std::string kind;      // function, class, struct, import
    std::string name;
    int         line = 0;
    std::string signature;
};

struct DependencyGraph {
    std::string language;
    std::string file_path;
    std::vector<std::string>  imports;
    std::vector<SourceSymbol> symbols;
    std::vector<std::string>  chunks; // Ordered chunks for cross-language LLM porting
};

class PolyglotTranspilerEngine {
public:
    static PolyglotTranspilerEngine& instance() noexcept;

    static std::string detect_language(const std::string& file_path);

    // Extracts imports, functions, types, and topological porting chunks
    DependencyGraph analyze_source(const std::string& file_path, const std::string& source_code) const;

    // Walks project directories and indexes AST symbol docs into HippocampusRag (DOMAIN_SELF_HARNESS)
    size_t index_self_harness_ast(const std::string& source_root_dir) const;

private:
    PolyglotTranspilerEngine() = default;
};

} // namespace kizuna::polyglot
