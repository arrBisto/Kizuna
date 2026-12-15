// ==============================================================================
// KIZUNA v3.2 — git_github_sync.cpp
// libgit2 Repository Manager, Ghost Worktrees & GitHub OAuth Device Flow
// ==============================================================================

#include "git_github_sync.h"
#include "vault_sodium.h"

#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <ctime>
#include <mutex>
#include <sstream>
#include <sys/stat.h>

#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
#include <git2.h>
#endif

namespace kizuna::git {

namespace {

constexpr const char* kGithubVaultAlias = "vault://github_oauth";
std::mutex g_git_mutex;

// Lightweight JSON string/int extractor for GitHub OAuth & REST payloads (zero external deps)
std::string json_get_string(const std::string& json, const std::string& key) {
    const std::string pattern = "\"" + key + "\"";
    size_t pos = json.find(pattern);
    if (pos == std::string::npos) return {};
    pos = json.find(':', pos + pattern.size());
    if (pos == std::string::npos) return {};
    pos = json.find_first_not_of(" \t\r\n", pos + 1);
    if (pos == std::string::npos || json[pos] != '"') return {};
    ++pos;
    std::string out;
    while (pos < json.size()) {
        const char c = json[pos++];
        if (c == '\\' && pos < json.size()) {
            const char esc = json[pos++];
            switch (esc) {
                case '"': out.push_back('"'); break;
                case '\\': out.push_back('\\'); break;
                case '/': out.push_back('/'); break;
                case 'n': out.push_back('\n'); break;
                case 't': out.push_back('\t'); break;
                default: out.push_back(esc); break;
            }
        } else if (c == '"') {
            break;
        } else {
            out.push_back(c);
        }
    }
    return out;
}

int json_get_int(const std::string& json, const std::string& key, int fallback) {
    const std::string pattern = "\"" + key + "\"";
    size_t pos = json.find(pattern);
    if (pos == std::string::npos) return fallback;
    pos = json.find(':', pos + pattern.size());
    if (pos == std::string::npos) return fallback;
    pos = json.find_first_not_of(" \t\r\n", pos + 1);
    if (pos == std::string::npos) return fallback;
    return static_cast<int>(std::strtol(json.c_str() + pos, nullptr, 10));
}

std::string json_escape(const std::string& in) {
    std::string out;
    out.reserve(in.size() + 8);
    for (char c : in) {
        switch (c) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default: out.push_back(c); break;
        }
    }
    return out;
}

std::string parse_primary_verified_email(const std::string& emails_json) {
    // Prefer {"email":"...","primary":true,"verified":true}
    size_t obj_start = 0;
    std::string fallback_verified;
    while ((obj_start = emails_json.find('{', obj_start)) != std::string::npos) {
        const size_t obj_end = emails_json.find('}', obj_start);
        if (obj_end == std::string::npos) break;
        const std::string obj = emails_json.substr(obj_start, obj_end - obj_start + 1);
        const std::string email = json_get_string(obj, "email");
        const bool is_primary = obj.find("\"primary\":true") != std::string::npos ||
                                obj.find("\"primary\": true") != std::string::npos;
        const bool is_verified = obj.find("\"verified\":true") != std::string::npos ||
                                 obj.find("\"verified\": true") != std::string::npos;
        if (!email.empty() && is_primary && is_verified) {
            return email;
        }
        if (!email.empty() && is_verified && fallback_verified.empty()) {
            fallback_verified = email;
        }
        obj_start = obj_end + 1;
    }
    return fallback_verified;
}

#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
int git_vault_credentials_cb(git_credential** out,
                             const char* /*url*/,
                             const char* /*username_from_url*/,
                             unsigned int allowed_types,
                             void* /*payload*/) {
    if (!(allowed_types & GIT_CREDENTIAL_USERPASS_PLAINTEXT)) {
        return GIT_PASSTHROUGH;
    }
    int cred_rc = GIT_PASSTHROUGH;
    kizuna::vault::VaultSodium::instance().with_secret_scoped(
        kGithubVaultAlias,
        [&](const char* token, size_t len) {
            std::string tok(token, len);
            cred_rc = git_credential_userpass_plaintext_new(out, "x-access-token", tok.c_str());
            if (!tok.empty()) {
                volatile char* p = tok.data();
                for (size_t i = 0; i < tok.size(); ++i) p[i] = 0;
            }
        });
    return cred_rc;
}

std::string last_git_error() {
    const git_error* err = git_error_last();
    return (err && err->message) ? std::string(err->message) : "unknown libgit2 error";
}
#endif

} // namespace

GitGitHubSync& GitGitHubSync::instance() noexcept {
    static GitGitHubSync inst;
    return inst;
}

bool GitGitHubSync::init(const std::string& workspace_root) noexcept {
    std::lock_guard<std::mutex> lock(g_git_mutex);
    workspace_root_ = workspace_root;
    ::mkdir(workspace_root_.c_str(), 0700);
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    if (!initialized_) {
        git_libgit2_init();
        initialized_ = true;
    }
#else
    initialized_ = true;
#endif
    return true;
}

void GitGitHubSync::shutdown() noexcept {
    std::lock_guard<std::mutex> lock(g_git_mutex);
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    if (initialized_) {
        git_libgit2_shutdown();
        initialized_ = false;
    }
#endif
}

DeviceCodeChallenge GitGitHubSync::start_device_flow(const std::string& client_id,
                                                     const std::string& scope) {
    DeviceCodeChallenge out{};
    if (client_id.empty()) {
        out.error = "GitHub OAuth Client ID required";
        return out;
    }
    const std::string body = "client_id=" + client_id + "&scope=" + scope;
    const auto resp = kizuna::vault::VaultSodium::public_http_request(
        "https://github.com/login/device/code",
        "POST",
        "application/x-www-form-urlencoded",
        body,
        {"Accept: application/json"});

    if (!resp.ok) {
        out.error = resp.error.empty() ? ("HTTP " + std::to_string(resp.status_code)) : resp.error;
        return out;
    }

    out.device_code = json_get_string(resp.body, "device_code");
    out.user_code = json_get_string(resp.body, "user_code");
    out.verification_uri = json_get_string(resp.body, "verification_uri");
    out.expires_in_sec = json_get_int(resp.body, "expires_in", 900);
    out.interval_sec = json_get_int(resp.body, "interval", 5);
    out.ok = !out.device_code.empty() && !out.user_code.empty();
    if (!out.ok) out.error = "Malformed GitHub device code response";
    return out;
}

int GitGitHubSync::poll_device_flow_once(const std::string& client_id,
                                         const std::string& device_code,
                                         GitHubProfile& out_profile,
                                         std::string& out_error) {
    const std::string body =
        "client_id=" + client_id +
        "&device_code=" + device_code +
        "&grant_type=urn:ietf:params:oauth:grant-type:device_code";

    const auto resp = kizuna::vault::VaultSodium::public_http_request(
        "https://github.com/login/oauth/access_token",
        "POST",
        "application/x-www-form-urlencoded",
        body,
        {"Accept: application/json"});

    if (!resp.ok) {
        out_error = resp.error.empty() ? ("HTTP " + std::to_string(resp.status_code)) : resp.error;
        return -1;
    }

    const std::string err = json_get_string(resp.body, "error");
    if (err == "authorization_pending") return 1;
    if (err == "slow_down") return 2;
    if (!err.empty()) {
        out_error = err;
        return -1;
    }

    std::string token = json_get_string(resp.body, "access_token");
    if (token.empty()) {
        out_error = "Missing access_token";
        return -1;
    }

    const bool stored = kizuna::vault::VaultSodium::instance().store_secret(
        kGithubVaultAlias, token.data(), token.size(),
        "Authorization", "Bearer ", "api.github.com");

    // Zeroize local token copy immediately after sealing inside VaultSodium
    volatile char* p = token.data();
    for (size_t i = 0; i < token.size(); ++i) p[i] = 0;
    token.clear();

    if (!stored) {
        out_error = "Failed to seal GitHub token in vault";
        return -1;
    }

    out_profile = fetch_authenticated_profile();
    return out_profile.authenticated ? 0 : -1;
}

bool GitGitHubSync::store_personal_access_token(const std::string& pat, GitHubProfile& out_profile) {
    if (pat.empty()) return false;
    if (!kizuna::vault::VaultSodium::instance().store_secret(
            kGithubVaultAlias, pat.data(), pat.size(),
            "Authorization", "Bearer ", "api.github.com")) {
        return false;
    }
    out_profile = fetch_authenticated_profile();
    return out_profile.authenticated;
}

GitHubProfile GitGitHubSync::fetch_authenticated_profile() {
    GitHubProfile prof{};
    const auto user_resp = kizuna::vault::VaultSodium::instance().brokered_http_request(
        kGithubVaultAlias,
        "https://api.github.com/user",
        "GET",
        "application/json",
        "",
        {"Accept: application/vnd.github+json", "X-GitHub-Api-Version: 2022-11-28"});

    if (!user_resp.ok) {
        return prof;
    }

    prof.login = json_get_string(user_resp.body, "login");
    prof.display_name = json_get_string(user_resp.body, "name");
    if (prof.display_name.empty()) prof.display_name = prof.login;
    prof.primary_email = json_get_string(user_resp.body, "email");
    prof.avatar_url = json_get_string(user_resp.body, "avatar_url");

    // Fetch primary verified email if profile email is private
    if (prof.primary_email.empty()) {
        const auto mail_resp = kizuna::vault::VaultSodium::instance().brokered_http_request(
            kGithubVaultAlias,
            "https://api.github.com/user/emails",
            "GET",
            "application/json",
            "",
            {"Accept: application/vnd.github+json", "X-GitHub-Api-Version: 2022-11-28"});
        if (mail_resp.ok) {
            prof.primary_email = parse_primary_verified_email(mail_resp.body);
        }
    }
    if (prof.primary_email.empty() && !prof.login.empty()) {
        prof.primary_email = prof.login + "@users.noreply.github.com";
    }

    prof.authenticated = !prof.login.empty();
    {
        std::lock_guard<std::mutex> lock(g_git_mutex);
        profile_ = prof;
    }
    return prof;
}

GitResult GitGitHubSync::create_remote_repo(const std::string& name,
                                            bool is_private,
                                            const std::string& description) {
    GitResult res{};
    const std::string body =
        "{\"name\":\"" + json_escape(name) +
        "\",\"private\":" + (is_private ? "true" : "false") +
        ",\"description\":\"" + json_escape(description) + "\"}";

    const auto resp = kizuna::vault::VaultSodium::instance().brokered_http_request(
        kGithubVaultAlias,
        "https://api.github.com/user/repos",
        "POST",
        "application/json",
        body,
        {"Accept: application/vnd.github+json", "X-GitHub-Api-Version: 2022-11-28"});

    res.ok = resp.ok;
    if (resp.ok) {
        res.summary = json_get_string(resp.body, "clone_url");
    } else {
        res.error = resp.error.empty() ? resp.body : resp.error;
    }
    return res;
}

GitResult GitGitHubSync::init_or_open_repo(const std::string& repo_dir) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) == 0) {
        res.ok = true;
        res.summary = "Opened repository: " + repo_dir;
        git_repository_free(repo);
        return res;
    }
    if (git_repository_init(&repo, repo_dir.c_str(), 0) == 0) {
        res.ok = true;
        res.summary = "Initialized repository: " + repo_dir;
        git_repository_free(repo);
    } else {
        res.error = last_git_error();
    }
#else
    (void)repo_dir;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::clone_repo(const std::string& remote_url, const std::string& dest_dir) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    git_clone_options opts = GIT_CLONE_OPTIONS_INIT;
    opts.fetch_opts.callbacks.credentials = &git_vault_credentials_cb;
    if (git_clone(&repo, remote_url.c_str(), dest_dir.c_str(), &opts) == 0) {
        res.ok = true;
        res.summary = "Cloned " + remote_url;
        git_repository_free(repo);
    } else {
        res.error = last_git_error();
    }
#else
    (void)remote_url; (void)dest_dir;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::commit_all(const std::string& repo_dir, const std::string& message) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) != 0) {
        res.error = last_git_error();
        return res;
    }

    git_index* idx = nullptr;
    if (git_repository_index(&idx, repo) != 0) {
        res.error = last_git_error();
        git_repository_free(repo);
        return res;
    }

    const char* paths[] = {"."};
    git_strarray pathspec{const_cast<char**>(paths), 1};
    git_index_add_all(idx, &pathspec, GIT_INDEX_ADD_DEFAULT, nullptr, nullptr);
    git_index_write(idx);

    git_oid tree_oid{};
    if (git_index_write_tree(&tree_oid, idx) != 0) {
        res.error = last_git_error();
        git_index_free(idx);
        git_repository_free(repo);
        return res;
    }

    git_tree* tree = nullptr;
    git_tree_lookup(&tree, repo, &tree_oid);

    const std::string author_name = profile_.display_name.empty() ? "KIZUNA User" : profile_.display_name;
    const std::string author_email = profile_.primary_email.empty() ? "kizuna@local.invalid" : profile_.primary_email;
    git_signature* sig = nullptr;
    git_signature_now(&sig, author_name.c_str(), author_email.c_str());

    git_oid parent_oid{};
    git_commit* parent_commit = nullptr;
    int parent_count = 0;
    if (git_reference_name_to_id(&parent_oid, repo, "HEAD") == 0) {
        if (git_commit_lookup(&parent_commit, repo, &parent_oid) == 0) {
            parent_count = 1;
        }
    }

    git_oid commit_oid{};
    const git_commit* parents[] = {parent_commit};
    const int rc = git_commit_create_v(
        &commit_oid, repo, "HEAD", sig, sig, "UTF-8",
        message.c_str(), tree, parent_count, parent_count ? parents[0] : nullptr);

    if (rc == 0) {
        char oid_hex[GIT_OID_HEXSZ + 1]{};
        git_oid_tostr(oid_hex, sizeof(oid_hex), &commit_oid);
        res.ok = true;
        res.commit_oid = oid_hex;
        res.summary = "Committed " + res.commit_oid.substr(0, 8);
    } else {
        res.error = last_git_error();
    }

    if (parent_commit) git_commit_free(parent_commit);
    if (sig) git_signature_free(sig);
    if (tree) git_tree_free(tree);
    git_index_free(idx);
    git_repository_free(repo);
#else
    (void)repo_dir; (void)message;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::push_origin(const std::string& repo_dir, const std::string& branch) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) != 0) {
        res.error = last_git_error();
        return res;
    }
    git_remote* remote = nullptr;
    if (git_remote_lookup(&remote, repo, "origin") != 0) {
        res.error = last_git_error();
        git_repository_free(repo);
        return res;
    }
    const std::string refspec_str = "refs/heads/" + branch + ":refs/heads/" + branch;
    char* refspecs[] = {const_cast<char*>(refspec_str.c_str())};
    git_strarray arr{refspecs, 1};
    git_push_options opts = GIT_PUSH_OPTIONS_INIT;
    opts.callbacks.credentials = &git_vault_credentials_cb;
    if (git_remote_push(remote, &arr, &opts) == 0) {
        res.ok = true;
        res.summary = "Pushed origin/" + branch;
    } else {
        res.error = last_git_error();
    }
    git_remote_free(remote);
    git_repository_free(repo);
#else
    (void)repo_dir; (void)branch;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::pull_origin(const std::string& repo_dir, const std::string& branch) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) != 0) {
        res.error = last_git_error();
        return res;
    }
    git_remote* remote = nullptr;
    if (git_remote_lookup(&remote, repo, "origin") != 0) {
        res.error = last_git_error();
        git_repository_free(repo);
        return res;
    }
    git_fetch_options opts = GIT_FETCH_OPTIONS_INIT;
    opts.callbacks.credentials = &git_vault_credentials_cb;
    if (git_remote_fetch(remote, nullptr, &opts, "pull") == 0) {
        res.ok = true;
        res.summary = "Fetched origin/" + branch;
    } else {
        res.error = last_git_error();
    }
    git_remote_free(remote);
    git_repository_free(repo);
#else
    (void)repo_dir; (void)branch;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::create_ghost_worktree(const std::string& repo_dir,
                                               const std::string& worktree_name,
                                               std::string& out_worktree_path) {
    GitResult res{};
    out_worktree_path = repo_dir + "/../.ghost_" + worktree_name;
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) != 0) {
        res.error = last_git_error();
        return res;
    }
    git_worktree* wt = nullptr;
    git_worktree_add_options opts = GIT_WORKTREE_ADD_OPTIONS_INIT;
    if (git_worktree_add(&wt, repo, worktree_name.c_str(), out_worktree_path.c_str(), &opts) == 0) {
        res.ok = true;
        res.summary = "Ghost worktree created at " + out_worktree_path;
        git_worktree_free(wt);
    } else {
        res.error = last_git_error();
    }
    git_repository_free(repo);
#else
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::remove_ghost_worktree(const std::string& repo_dir,
                                               const std::string& worktree_name) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) != 0) {
        res.error = last_git_error();
        return res;
    }
    git_worktree* wt = nullptr;
    if (git_worktree_lookup(&wt, repo, worktree_name.c_str()) == 0) {
        git_worktree_prune_options opts = GIT_WORKTREE_PRUNE_OPTIONS_INIT;
        opts.flags = GIT_WORKTREE_PRUNE_VALID | GIT_WORKTREE_PRUNE_WORKING_TREE;
        if (git_worktree_prune(wt, &opts) == 0) {
            res.ok = true;
            res.summary = "Pruned ghost worktree: " + worktree_name;
        } else {
            res.error = last_git_error();
        }
        git_worktree_free(wt);
    } else {
        res.error = last_git_error();
    }
    git_repository_free(repo);
#else
    (void)repo_dir; (void)worktree_name;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

GitResult GitGitHubSync::create_ai_checkpoint(const std::string& repo_dir, const std::string& label) {
    const std::string msg = "ai-auto-save: " + label;
    return commit_all(repo_dir, msg);
}

GitResult GitGitHubSync::rollback_to_ref(const std::string& repo_dir, const std::string& ref_name) {
    GitResult res{};
#if defined(KIZUNA_HAS_LIBGIT2) && KIZUNA_HAS_LIBGIT2
    git_repository* repo = nullptr;
    if (git_repository_open(&repo, repo_dir.c_str()) != 0) {
        res.error = last_git_error();
        return res;
    }
    git_object* obj = nullptr;
    if (git_revparse_single(&obj, repo, ref_name.c_str()) != 0) {
        res.error = last_git_error();
        git_repository_free(repo);
        return res;
    }
    git_checkout_options opts = GIT_CHECKOUT_OPTIONS_INIT;
    opts.checkout_strategy = GIT_CHECKOUT_FORCE;
    if (git_reset(repo, obj, GIT_RESET_HARD, &opts) == 0) {
        res.ok = true;
        res.summary = "Rolled back to " + ref_name;
    } else {
        res.error = last_git_error();
    }
    git_object_free(obj);
    git_repository_free(repo);
#else
    (void)repo_dir; (void)ref_name;
    res.error = "libgit2 unavailable in this build";
#endif
    return res;
}

} // namespace kizuna::git
