//! KIZUNA v3.2 — Unified Rust Core (`librog_rust_core.a`)
//! Provides read-only ELF/DWARF binary inspection (for debugging compiled C++/Rust/Godot `.so`
//! libraries), BLAKE3 checksums, Shannon entropy analysis, and Craft Anything visual QA metrics
//! (SSIM & PSNR) over a panic-safe C-ABI interface.

use blake3::Hasher;
use goblin::elf::Elf;
use object::{Object, ObjectSection, ObjectSymbol};
use serde::Serialize;
use std::ffi::{CStr, CString};
use std::os::raw::{c_char, c_double, c_int};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::slice;

#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct KizunaVisualQaMetrics {
    pub ssim: c_double,
    pub psnr_db: c_double,
    pub mse: c_double,
    pub valid: c_int,
}

#[derive(Serialize)]
struct ElfSectionInfo {
    name: String,
    address: String,
    offset: u64,
    size: u64,
    entropy: f64,
    is_executable: bool,
    is_writable: bool,
}

#[derive(Serialize)]
struct ElfSymbolInfo {
    name: String,
    address: String,
    size: u64,
    is_defined: bool,
    is_global: bool,
}

#[derive(Serialize)]
struct ElfInspectionReport {
    format: String,
    machine: String,
    entry_point: String,
    is_64bit: bool,
    is_little_endian: bool,
    blake3: String,
    overall_entropy: f64,
    soname: Option<String>,
    needed_libraries: Vec<String>,
    has_dwarf_debug: bool,
    section_count: usize,
    symbol_count: usize,
    sections: Vec<ElfSectionInfo>,
    top_symbols: Vec<ElfSymbolInfo>,
}

fn to_c_string(s: String) -> *mut c_char {
    match CString::new(s) {
        Ok(cs) => cs.into_raw(),
        Err(_) => CString::new("{\"error\":\"interior_nul\"}").unwrap().into_raw(),
    }
}

fn calc_entropy(bytes: &[u8]) -> f64 {
    if bytes.is_empty() {
        return 0.0;
    }
    let mut counts = [0u64; 256];
    for &b in bytes {
        counts[b as usize] += 1;
    }
    let total = bytes.len() as f64;
    let mut entropy = 0.0;
    for &c in &counts {
        if c > 0 {
            let p = (c as f64) / total;
            entropy -= p * p.log2();
        }
    }
    (entropy * 10_000.0).round() / 10_000.0
}

fn calc_blake3_hex(bytes: &[u8]) -> String {
    let mut hasher = Hasher::new();
    hasher.update(bytes);
    hasher.finalize().to_hex().to_string()
}

/// Frees a heap-allocated C string previously returned by any `kizuna_rust_*` function.
#[no_mangle]
pub extern "C" fn kizuna_rust_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        unsafe {
            let _ = CString::from_raw(ptr);
        }
    }
}

/// Computes the 64-character lowercase BLAKE3 hex digest for an arbitrary byte buffer.
#[no_mangle]
pub extern "C" fn kizuna_rust_blake3_hex(data: *const u8, len: usize) -> *mut c_char {
    if data.is_null() && len > 0 {
        return to_c_string(String::new());
    }
    let res = catch_unwind(AssertUnwindSafe(|| {
        let bytes = if len == 0 {
            &[]
        } else {
            unsafe { slice::from_raw_parts(data, len) }
        };
        calc_blake3_hex(bytes)
    }));
    to_c_string(res.unwrap_or_default())
}

/// Computes Shannon entropy in bits per byte [0.0, 8.0].
#[no_mangle]
pub extern "C" fn kizuna_rust_shannon_entropy(data: *const u8, len: usize) -> c_double {
    if data.is_null() || len == 0 {
        return 0.0;
    }
    catch_unwind(AssertUnwindSafe(|| {
        let bytes = unsafe { slice::from_raw_parts(data, len) };
        calc_entropy(bytes)
    }))
    .unwrap_or(0.0)
}

/// Read-only ELF / DWARF inspector returning a structured JSON report.
/// Intended strictly for inspecting compiled C++, Rust, and Godot GDExtension libraries.
#[no_mangle]
pub extern "C" fn kizuna_rust_inspect_elf_json(data: *const u8, len: usize) -> *mut c_char {
    if data.is_null() || len < 64 {
        return to_c_string("{\"error\":\"buffer_too_small\"}".to_string());
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let bytes = unsafe { slice::from_raw_parts(data, len) };
        let digest = calc_blake3_hex(bytes);
        let total_entropy = calc_entropy(bytes);

        let elf = match Elf::parse(bytes) {
            Ok(e) => e,
            Err(err) => {
                return format!("{{\"error\":\"elf_parse_failed\",\"detail\":\"{}\"}}", err);
            }
        };

        let machine = match elf.header.e_machine {
            goblin::elf::header::EM_AARCH64 => "aarch64",
            goblin::elf::header::EM_ARM => "arm",
            goblin::elf::header::EM_X86_64 => "x86_64",
            goblin::elf::header::EM_386 => "x86",
            goblin::elf::header::EM_RISCV => "riscv",
            other => {
                return serde_json::json!({
                    "format": "ELF",
                    "machine": format!("unknown({})", other),
                    "blake3": digest,
                    "overall_entropy": total_entropy
                })
                .to_string();
            }
        }
        .to_string();

        let mut sections = Vec::new();
        let mut has_dwarf = false;
        for sh in &elf.section_headers {
            let name = elf
                .shdr_strtab
                .get_at(sh.sh_name)
                .unwrap_or("")
                .to_string();
            if name.starts_with(".debug_") {
                has_dwarf = true;
            }
            let start = sh.sh_offset as usize;
            let end = start.saturating_add(sh.sh_size as usize).min(bytes.len());
            let sec_entropy = if sh.sh_type != goblin::elf::section_header::SHT_NOBITS && start < end {
                calc_entropy(&bytes[start..end])
            } else {
                0.0
            };
            sections.push(ElfSectionInfo {
                name,
                address: format!("0x{:x}", sh.sh_addr),
                offset: sh.sh_offset,
                size: sh.sh_size,
                entropy: sec_entropy,
                is_executable: (sh.sh_flags & (goblin::elf::section_header::SHF_EXECINSTR as u64)) != 0,
                is_writable: (sh.sh_flags & (goblin::elf::section_header::SHF_WRITE as u64)) != 0,
            });
        }

        let mut top_symbols = Vec::new();
        let mut total_symbol_count = 0usize;
        if let Ok(obj) = object::File::parse(bytes) {
            for sym in obj.symbols() {
                total_symbol_count += 1;
                if top_symbols.len() < 128 {
                    if let Ok(name) = sym.name() {
                        if !name.is_empty() {
                            top_symbols.push(ElfSymbolInfo {
                                name: name.to_string(),
                                address: format!("0x{:x}", sym.address()),
                                size: sym.size(),
                                is_defined: sym.is_definition(),
                                is_global: sym.is_global(),
                            });
                        }
                    }
                }
            }
            // Also inspect dynamic symbols if stripped of static .symtab
            if total_symbol_count == 0 {
                for sym in obj.dynamic_symbols() {
                    total_symbol_count += 1;
                    if top_symbols.len() < 128 {
                        if let Ok(name) = sym.name() {
                            if !name.is_empty() {
                                top_symbols.push(ElfSymbolInfo {
                                    name: name.to_string(),
                                    address: format!("0x{:x}", sym.address()),
                                    size: sym.size(),
                                    is_defined: sym.is_definition(),
                                    is_global: sym.is_global(),
                                });
                            }
                        }
                    }
                }
            }
            if !has_dwarf {
                has_dwarf = obj.section_by_name(".debug_info").is_some();
            }
        }

        let report = ElfInspectionReport {
            format: "ELF".to_string(),
            machine,
            entry_point: format!("0x{:x}", elf.entry),
            is_64bit: elf.is_64,
            is_little_endian: elf.little_endian,
            blake3: digest,
            overall_entropy: total_entropy,
            soname: elf.soname.map(|s| s.to_string()),
            needed_libraries: elf.libraries.iter().map(|s| s.to_string()).collect(),
            has_dwarf_debug: has_dwarf,
            section_count: sections.len(),
            symbol_count: total_symbol_count,
            sections,
            top_symbols,
        };

        serde_json::to_string(&report).unwrap_or_else(|_| "{\"error\":\"json_serialize\"}".to_string())
    }));

    to_c_string(res.unwrap_or_else(|_| "{\"error\":\"rust_panic\"}".to_string()))
}

/// Reads an ELF file from disk (read-only) and produces the JSON inspection report.
#[no_mangle]
pub extern "C" fn kizuna_rust_inspect_elf_path(path_ptr: *const c_char) -> *mut c_char {
    if path_ptr.is_null() {
        return to_c_string("{\"error\":\"null_path\"}".to_string());
    }
    let res = catch_unwind(AssertUnwindSafe(|| {
        let cstr = unsafe { CStr::from_ptr(path_ptr) };
        let path = match cstr.to_str() {
            Ok(p) => p,
            Err(_) => return "{\"error\":\"invalid_utf8_path\"}".to_string(),
        };
        match std::fs::read(path) {
            Ok(bytes) => {
                let ptr = kizuna_rust_inspect_elf_json(bytes.as_ptr(), bytes.len());
                let json = unsafe { CStr::from_ptr(ptr).to_string_lossy().into_owned() };
                kizuna_rust_free_string(ptr);
                json
            }
            Err(e) => serde_json::json!({ "error": "io_error", "detail": e.to_string() }).to_string(),
        }
    }));
    to_c_string(res.unwrap_or_else(|_| "{\"error\":\"rust_panic\"}".to_string()))
}

/// Craft Anything visual QA: computes luma SSIM, MSE, and PSNR (dB) between two RGBA8 or RGB8 images.
#[no_mangle]
pub extern "C" fn kizuna_rust_compare_images_ssim(
    img_a: *const u8,
    img_b: *const u8,
    width: usize,
    height: usize,
    channels: usize,
) -> KizunaVisualQaMetrics {
    let invalid = KizunaVisualQaMetrics {
        ssim: 0.0,
        psnr_db: 0.0,
        mse: 0.0,
        valid: 0,
    };
    if img_a.is_null() || img_b.is_null() || width < 8 || height < 8 || (channels != 3 && channels != 4) {
        return invalid;
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let pixel_count = width.saturating_mul(height);
        let byte_count = pixel_count.saturating_mul(channels);
        let a = unsafe { slice::from_raw_parts(img_a, byte_count) };
        let b = unsafe { slice::from_raw_parts(img_b, byte_count) };

        let mut luma_a = vec![0.0f64; pixel_count];
        let mut luma_b = vec![0.0f64; pixel_count];
        let mut mse_sum = 0.0f64;

        for i in 0..pixel_count {
            let base = i * channels;
            let ya = 0.299 * (a[base] as f64) + 0.587 * (a[base + 1] as f64) + 0.114 * (a[base + 2] as f64);
            let yb = 0.299 * (b[base] as f64) + 0.587 * (b[base + 1] as f64) + 0.114 * (b[base + 2] as f64);
            luma_a[i] = ya;
            luma_b[i] = yb;
            let diff = ya - yb;
            mse_sum += diff * diff;
        }

        let mse = mse_sum / (pixel_count as f64);
        let psnr_db = if mse <= 1e-12 {
            99.0
        } else {
            10.0 * ((255.0 * 255.0) / mse).log10()
        };

        // Windowed 8x8 SSIM average (L=255, K1=0.01, K2=0.03)
        let c1 = (0.01 * 255.0f64).powi(2);
        let c2 = (0.03 * 255.0f64).powi(2);
        let win = 8usize;
        let n_win = (win * win) as f64;
        let mut ssim_sum = 0.0f64;
        let mut windows = 0u64;

        let mut y = 0usize;
        while y + win <= height {
            let mut x = 0usize;
            while x + win <= width {
                let mut sum_a = 0.0f64;
                let mut sum_b = 0.0f64;
                let mut sum_aa = 0.0f64;
                let mut sum_bb = 0.0f64;
                let mut sum_ab = 0.0f64;

                for dy in 0..win {
                    let row = (y + dy) * width;
                    for dx in 0..win {
                        let va = luma_a[row + x + dx];
                        let vb = luma_b[row + x + dx];
                        sum_a += va;
                        sum_b += vb;
                        sum_aa += va * va;
                        sum_bb += vb * vb;
                        sum_ab += va * vb;
                    }
                }

                let mu_a = sum_a / n_win;
                let mu_b = sum_b / n_win;
                let var_a = (sum_aa / n_win - mu_a * mu_a).max(0.0);
                let var_b = (sum_bb / n_win - mu_b * mu_b).max(0.0);
                let cov_ab = sum_ab / n_win - mu_a * mu_b;

                let num = (2.0 * mu_a * mu_b + c1) * (2.0 * cov_ab + c2);
                let den = (mu_a * mu_a + mu_b * mu_b + c1) * (var_a + var_b + c2);
                ssim_sum += num / den;
                windows += 1;
                x += win;
            }
            y += win;
        }

        let ssim = if windows > 0 { ssim_sum / (windows as f64) } else { 0.0 };
        KizunaVisualQaMetrics {
            ssim,
            psnr_db,
            mse,
            valid: 1,
        }
    }));

    res.unwrap_or(invalid)
}
