#include <jni.h>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

// Cryptic symbolic state-machine aliases to keep native binary logic non-obvious
#define _τ_u8   uint8_t
#define _τ_u32  uint32_t
#define _τ_u64  uint64_t
#define _τ_sz   size_t
#define _τ_rot(x, n) (((x) >> (n)) | ((x) << (32 - (n))))

namespace {

static const _τ_u8 K_HASH_LUT[32] = { 0x44, 0x5A, 0xF4, 0x54, 0x0E, 0xA2, 0xF8, 0x90, 0x45, 0x29, 0xB6, 0x40, 0xC1, 0xC0, 0x23, 0x5B, 0x40, 0x17, 0xFD, 0x6A, 0x67, 0xB8, 0x25, 0xB2, 0x75, 0x7A, 0xD8, 0x45, 0xD2, 0x50, 0x42, 0x39 };
static const _τ_u8 K_HASH_APP[32] = { 0xEB, 0xCB, 0x80, 0x88, 0x00, 0xEB, 0xF9, 0x26, 0xAD, 0x9C, 0x26, 0xE6, 0x7D, 0xDA, 0x2A, 0x57, 0x32, 0x62, 0x27, 0x4D, 0x99, 0x99, 0x67, 0x1B, 0x33, 0xBF, 0xA4, 0xC0, 0x2C, 0x0C, 0x73, 0x0C };
static const _τ_u8 K_HASH_PKG[32] = { 0x0F, 0x16, 0x0A, 0x84, 0x50, 0xE8, 0xBA, 0xE3, 0xD6, 0x07, 0x02, 0xAB, 0xDB, 0xD3, 0x3D, 0x0F, 0x9C, 0x38, 0xD4, 0xD5, 0xF9, 0x57, 0xB3, 0xCF, 0xD7, 0x6D, 0x55, 0x88, 0x51, 0x9F, 0x52, 0x49 };
static const _τ_u8 K_HASH_DB[32]  = { 0xD2, 0x75, 0xAC, 0x35, 0x21, 0xAC, 0x89, 0x04, 0xB6, 0x3B, 0xA1, 0xBB, 0x4A, 0x81, 0x7C, 0xAF, 0x8F, 0x8A, 0x9E, 0x75, 0xF4, 0x61, 0x76, 0xD4, 0x3E, 0xCE, 0x7F, 0xFE, 0x73, 0xD0, 0xD8, 0x2A };
static const _τ_u8 K_HASH_ADM[32] = { 0x30, 0xE7, 0x8F, 0x6F, 0xC0, 0xD9, 0xF5, 0x43, 0x70, 0xD7, 0xD7, 0x72, 0x9F, 0xEC, 0x01, 0x70, 0x8A, 0x90, 0x9C, 0x26, 0x3C, 0xE8, 0xA1, 0xDB, 0x47, 0x0F, 0x39, 0x1C, 0xB9, 0xF1, 0x36, 0xAA };
static const _τ_u8 K_HASH_LNG[32] = { 0x48, 0x47, 0xED, 0x06, 0x57, 0xE1, 0x99, 0x26, 0x07, 0x1D, 0x58, 0x99, 0xFF, 0x95, 0xA0, 0x16, 0xA1, 0xD0, 0x1C, 0xCB, 0xEF, 0x14, 0x62, 0xC0, 0x90, 0x21, 0x60, 0x28, 0x75, 0x4C, 0xC8, 0x01 };
static const _τ_u8 K_HASH_CMB[32] = { 0x0E, 0xAE, 0xCA, 0x59, 0x0A, 0xB3, 0xC1, 0x36, 0x50, 0x56, 0xE6, 0xE1, 0x99, 0x74, 0x32, 0x8F, 0x1C, 0x87, 0xFD, 0xF4, 0xA8, 0x00, 0xBD, 0xAA, 0x64, 0x27, 0x02, 0x9C, 0x27, 0x6D, 0xC1, 0x25 };
static const _τ_u8 K_SEED[32]     = { 0x57, 0xBA, 0x30, 0x3F, 0x85, 0xB0, 0x87, 0xE9, 0xE1, 0xB9, 0xAB, 0xC5, 0x2D, 0xA5, 0x25, 0x91, 0x5E, 0x23, 0xAF, 0xEA, 0xD8, 0xC6, 0x6B, 0xF5, 0x82, 0xB8, 0x7A, 0x16, 0x29, 0x5B, 0x51, 0xFE };
static const _τ_u8 K_P0[78]       = { 0x65, 0x4F, 0xEA, 0x3C, 0x31, 0xFA, 0xD7, 0x16, 0xFE, 0x6D, 0xC4, 0x57, 0x4B, 0x43, 0x4E, 0xDA, 0x0D, 0x2C, 0x3B, 0x13, 0x9D, 0xB2, 0x48, 0x21, 0x04, 0x6F, 0xB6, 0xB9, 0x1F, 0x25, 0x9A, 0x8D, 0x0F, 0x0D, 0x20, 0x79, 0x75, 0x3B, 0xF1, 0x86, 0xBC, 0xEA, 0x16, 0x00, 0xA1, 0x10, 0x45, 0x2D, 0xC6, 0x85, 0xBA, 0xBF, 0x68, 0x19, 0x02, 0xEC, 0x20, 0x56, 0xC2, 0x3E, 0x3B, 0x88, 0x18, 0xD1, 0x1A, 0x4A, 0x9D, 0xCF, 0xCA, 0x7D, 0xBA, 0x22, 0xE4, 0xF5, 0x4F, 0xE2, 0x21, 0x3A };
static const _τ_u8 K_P1[80]       = { 0x9A, 0x4F, 0x1C, 0xAB, 0x24, 0x79, 0x9E, 0x3E, 0xBF, 0x59, 0x4C, 0x08, 0x8B, 0x11, 0x25, 0x1F, 0xA0, 0x15, 0xA2, 0x2C, 0x1D, 0xE3, 0x4D, 0x91, 0xBE, 0x8C, 0x6A, 0x12, 0x6E, 0x59, 0x45, 0x89, 0x43, 0x4D, 0xF1, 0xEE, 0x23, 0x25, 0x96, 0xF7, 0xFD, 0xF0, 0xCA, 0x8C, 0xA4, 0x68, 0xF1, 0x37, 0x3C, 0x41, 0x17, 0xF1, 0x36, 0x0E, 0xE0, 0x07, 0x4A, 0xE5, 0x40, 0x34, 0x5D, 0x6B, 0x27, 0x4D, 0x29, 0xE8, 0x7D, 0x15, 0x68, 0xC1, 0xC6, 0x98, 0x89, 0x9B, 0xB1, 0x02, 0x8D, 0x9C, 0x8A, 0xD1 };
static const _τ_u8 K_P2[67]       = { 0x04, 0x20, 0xE4, 0xFF, 0xA1, 0x57, 0x90, 0xE2, 0xE9, 0x11, 0xF1, 0x77, 0x9B, 0x97, 0x1E, 0x80, 0x66, 0x56, 0xA2, 0x2E, 0x01, 0x65, 0x7F, 0x22, 0x4A, 0x38, 0x94, 0x1A, 0x24, 0xCD, 0x13, 0x55, 0x8A, 0xA2, 0xEA, 0x28, 0x46, 0x98, 0x9B, 0x36, 0x1C, 0xDF, 0xC8, 0xFD, 0xF3, 0xFB, 0xCE, 0xF3, 0x1D, 0x90, 0xCE, 0xD6, 0x36, 0xA8, 0x69, 0x7E, 0xB2, 0x36, 0x72, 0x67, 0x23, 0xF4, 0x95, 0x1A, 0x75, 0x0F, 0xEB };
static const _τ_u8 K_SA[16]       = { 0x9D, 0x5E, 0x25, 0x07, 0x61, 0xD1, 0xB4, 0xB1, 0x7F, 0xDD, 0x69, 0x12, 0xC5, 0xC1, 0x5A, 0x67 };
static const _τ_u8 K_SV[20]       = { 0x7E, 0x53, 0x26, 0x0D, 0x86, 0xF1, 0x08, 0x86, 0xC8, 0x67, 0xB5, 0xE2, 0x6F, 0xB8, 0x97, 0x46, 0xD5, 0xF7, 0xEB, 0xE8 };
static const _τ_u8 K_VP[32]       = { 0x16, 0x02, 0x46, 0x6A, 0xA4, 0x55, 0x64, 0x6C, 0xA0, 0xBE, 0xDC, 0xA5, 0xB6, 0xCB, 0xF3, 0x91, 0x3A, 0x7B, 0x2E, 0x8D, 0x90, 0x09, 0xD7, 0xE6, 0x62, 0x7B, 0xB3, 0xD8, 0xE6, 0xEF, 0x71, 0xAD };
static const _τ_u8 K_AP[32]       = { 0x3C, 0x2A, 0xCC, 0xFF, 0x63, 0x80, 0xB2, 0x17, 0x94, 0x0B, 0xEB, 0x3E, 0x50, 0x79, 0x8E, 0xE7, 0x5A, 0xB0, 0x76, 0x99, 0x67, 0x8B, 0xBE, 0xDF, 0x64, 0xA7, 0xAF, 0xEB, 0x75, 0x83, 0x1C, 0x3D };

static const _τ_u8 S_CLS_BRIDGE[40]  = { 0x74, 0x60, 0x26, 0xD0, 0x02, 0xE9, 0xE2, 0xD2, 0xB7, 0x7D, 0x6E, 0x10, 0x3C, 0x46, 0x34, 0xFA, 0xE5, 0xC2, 0xAF, 0xA6, 0xD8, 0x7F, 0x42, 0x49, 0x1E, 0x07, 0x0E, 0x0C, 0xB7, 0x9A, 0x8E, 0x91, 0x73, 0x4B, 0x2D, 0x16, 0x03, 0xF8, 0xDE, 0xB5 };
static const _τ_u8 S_PROC_STATUS[18] = { 0x0C, 0x45, 0x39, 0x24, 0x08, 0x34, 0xC0, 0x9E, 0x8F, 0x8B, 0x3C, 0x58, 0x47, 0x0E, 0x13, 0xFE, 0xD0, 0x75 };
static const _τ_u8 S_PROC_MAPS[16]   = { 0x1E, 0x33, 0x23, 0xF6, 0xDA, 0x06, 0xCA, 0xAC, 0x9D, 0x8D, 0x0E, 0x34, 0x28, 0x0B, 0xFA, 0x1F };
static const _τ_u8 S_TRACER[11]      = { 0x15, 0x21, 0x04, 0xFA, 0xE4, 0xC9, 0x9D, 0x88, 0x75, 0x29, 0x35 };
static const _τ_u8 S_FRIDA1[6]       = { 0x35, 0x17, 0x0E, 0xCD, 0xBA, 0x4D };
static const _τ_u8 S_FRIDA2[7]       = { 0x19, 0x03, 0xDE, 0xCA, 0xC4, 0xBF, 0x8D };
static const _τ_u8 S_FRIDA3[8]       = { 0x1F, 0xF8, 0xE7, 0xB4, 0xA8, 0x8A, 0x83, 0xD1 };
static const _τ_u8 S_FRIDA4[10]      = { 0xF0, 0xEA, 0xC9, 0xA8, 0x97, 0x8F, 0x4E, 0x4D, 0x36, 0x45 };
static const _τ_u8 S_FRIDA5[7]       = { 0xEB, 0xDC, 0xD6, 0x90, 0x8A, 0x62, 0xBD };
static const _τ_u8 S_LIB_SELF[20]    = { 0xCF, 0xAE, 0xA9, 0x9A, 0x79, 0x76, 0x46, 0x22, 0x0D, 0x24, 0xE8, 0xE1, 0xD2, 0x8A, 0x7B, 0x6D, 0xAD, 0x48, 0x3C, 0x59 };
static const _τ_u8 S_TMP_DIR[16]     = { 0x9A, 0xCB, 0xB8, 0x77, 0x5C, 0x82, 0x4D, 0x32, 0x26, 0xD8, 0xCD, 0xF2, 0xA1, 0xA4, 0x81, 0xA3 };
static const _τ_u8 S_M1[12]          = { 0x77, 0x6C, 0x31, 0x08, 0x0F, 0xF8, 0xF5, 0xC9, 0x96, 0x79, 0x70, 0x3F };
static const _τ_u8 S_S1[4]           = { 0x01, 0x74, 0x54, 0xBF };
static const _τ_u8 S_M2[21]          = { 0x57, 0x4C, 0x11, 0xE8, 0xEF, 0xD8, 0x8F, 0xB4, 0x7B, 0x64, 0x4F, 0x38, 0x58, 0x27, 0x10, 0xCD, 0xCD, 0xA4, 0x91, 0x78, 0x21 };
static const _τ_u8 S_S2[96]          = { 0x61, 0x2F, 0x13, 0x00, 0xDF, 0xA4, 0x56, 0x7B, 0x78, 0x6D, 0x5E, 0x5E, 0xF2, 0x07, 0xF3, 0xE0, 0xC7, 0xB6, 0xC2, 0x3B, 0x4B, 0x44, 0x1F, 0x28, 0x26, 0xCF, 0xBC, 0xBD, 0x9E, 0xCE, 0x52, 0x43, 0x3B, 0x14, 0x17, 0x06, 0x1A, 0xCF, 0x9B, 0x88, 0x6F, 0x6C, 0x96, 0x1B, 0x00, 0xED, 0xDE, 0x9E, 0xDA, 0xA7, 0x7B, 0x58, 0x47, 0x46, 0xEA, 0x3B, 0xE3, 0xCC, 0xCF, 0xB0, 0xE6, 0x8F, 0x84, 0x3D, 0x2E, 0xCE, 0xDA, 0xF3, 0xE3, 0xAC, 0x97, 0x86, 0x32, 0x4F, 0x53, 0x10, 0x0F, 0xF4, 0x96, 0xDB, 0xC8, 0xAD, 0x6E, 0x9E, 0x82, 0x37, 0x23, 0x20, 0xE7, 0xC6, 0x02, 0xCA, 0x83, 0x4C, 0x4B, 0xD7 };
static const _τ_u8 S_M3[22]          = { 0x37, 0x2C, 0xF1, 0xC8, 0xCF, 0xB8, 0xB0, 0x8D, 0x5A, 0x38, 0x2C, 0x2B, 0xEC, 0xFD, 0xF1, 0xB7, 0x96, 0x84, 0x87, 0x63, 0x52, 0x73 };
static const _τ_u8 S_S3[60]          = { 0x41, 0xCF, 0xF3, 0xE0, 0xBF, 0x84, 0xB6, 0x5B, 0x58, 0x4D, 0x3E, 0xBE, 0x12, 0xE7, 0xD3, 0xC0, 0xA7, 0x96, 0x22, 0x5B, 0x2B, 0x24, 0xFF, 0x08, 0x06, 0xAF, 0x9C, 0x9D, 0x7E, 0x2E, 0x72, 0x23, 0x1B, 0xF4, 0xF7, 0xE6, 0x7A, 0x7A, 0x93, 0x20, 0x72, 0x2F, 0x33, 0xF0, 0xEF, 0xD4, 0x76, 0xBB, 0xA8, 0x8D, 0x4E, 0x7E, 0x62, 0x17, 0x03, 0x00, 0xC7, 0xA6, 0xE2, 0xEF };
static const _τ_u8 S_M4[17]          = { 0x17, 0x0C, 0xD1, 0xA8, 0xAF, 0x98, 0x50, 0x6D, 0x3A, 0x18, 0x0C, 0x0B, 0x02, 0xDF, 0xC6, 0x93, 0x99 };
static const _τ_u8 S_S4[44]          = { 0xA1, 0xEF, 0xD3, 0xC0, 0x9F, 0x64, 0x96, 0x3B, 0x38, 0x2D, 0x1E, 0x9E, 0xB2, 0xC7, 0xB3, 0xA0, 0x87, 0x76, 0x02, 0xFB, 0x0B, 0x04, 0xDF, 0xE8, 0x66, 0x8F, 0x7C, 0x7D, 0x5E, 0x0E, 0x12, 0x03, 0xFB, 0xD4, 0xD7, 0xC6, 0x5A, 0x9A, 0x33, 0x60, 0x80, 0x42, 0xFB, 0xEF };
static const _τ_u8 S_HOOK1[8]        = { 0xCB, 0xCC, 0x9B, 0xA0, 0x7C, 0x46, 0x2F, 0x05 };
static const _τ_u8 S_HOOK2[8]        = { 0xD5, 0xBA, 0x8D, 0x70, 0x6D, 0x52, 0x4D, 0x17 };
static const _τ_u8 S_HOOK3[9]        = { 0xA7, 0xA6, 0x91, 0x85, 0x64, 0x27, 0x19, 0x12, 0x5B };
static const _τ_u8 S_HOOK4[16]       = { 0xAE, 0x78, 0x5A, 0x49, 0x44, 0x23, 0x1C, 0xED, 0xC8, 0xB6, 0xA8, 0xA7, 0x91, 0x84, 0x47, 0xCB };
static const _τ_u8 S_HOOK5[6]        = { 0x8D, 0x8A, 0x71, 0x5A, 0x2B, 0xE9 };

static void _τ_unmask(const _τ_u8* src, _τ_sz len, _τ_u8 salt, _τ_u8* dst) {
    for (_τ_sz i = 0; i < len; ++i) {
        _τ_u8 s = static_cast<_τ_u8>((src[i] - ((i * 13) & 0xFF)) & 0xFF);
        dst[i] = static_cast<_τ_u8>(s ^ ((salt + i * 37) & 0xFF));
    }
}

static std::string _τ_str(const _τ_u8* src, _τ_sz len, _τ_u8 salt) {
    std::vector<_τ_u8> buf(len);
    _τ_unmask(src, len, salt, buf.data());
    std::string out(reinterpret_cast<const char*>(buf.data()));
    std::memset(buf.data(), 0, len);
    return out;
}

struct _τ_Sha256 {
    _τ_u32 state[8];
    _τ_u64 bitlen;
    _τ_u8 data[64];
    _τ_sz datalen;

    void init() {
        state[0] = 0x6a09e667u; state[1] = 0xbb67ae85u;
        state[2] = 0x3c6ef372u; state[3] = 0xa54ff53au;
        state[4] = 0x510e527fu; state[5] = 0x9b05688cu;
        state[6] = 0x1f83d9abu; state[7] = 0x5be0cd19u;
        bitlen = 0;
        datalen = 0;
    }

    void transform() {
        static const _τ_u32 K[64] = {
            0x428a2f98u,0x71374491u,0xb5c0fbcfu,0xe9b5dba5u,0x3956c25bu,0x59f111f1u,0x923f82a4u,0xab1c5ed5u,
            0xd807aa98u,0x12835b01u,0x243185beu,0x550c7dc3u,0x72be5d74u,0x80deb1feu,0x9bdc06a7u,0xc19bf174u,
            0xe49b69c1u,0xefbe4786u,0x0fc19dc6u,0x240ca1ccu,0x2de92c6fu,0x4a7484aau,0x5cb0a9dcu,0x76f988dau,
            0x983e5152u,0xa831c66du,0xb00327c8u,0xbf597fc7u,0xc6e00bf3u,0xd5a79147u,0x06ca6351u,0x14292967u,
            0x27b70a85u,0x2e1b2138u,0x4d2c6dfcu,0x53380d13u,0x650a7354u,0x766a0abbu,0x81c2c92eu,0x92722c85u,
            0xa2bfe8a1u,0xa81a664bu,0xc24b8b70u,0xc76c51a3u,0xd192e819u,0xd6990624u,0xf40e3585u,0x106aa070u,
            0x19a4c116u,0x1e376c08u,0x2748774cu,0x34b0bcb5u,0x391c0cb3u,0x4ed8aa4au,0x5b9cca4fu,0x682e6ff3u,
            0x748f82eeu,0x78a5636fu,0x84c87814u,0x8cc70208u,0x90befffau,0xa4506cebu,0xbef9a3f7u,0xc67178f2u
        };
        _τ_u32 m[64];
        for (int i = 0, j = 0; i < 16; ++i, j += 4) {
            m[i] = (static_cast<_τ_u32>(data[j]) << 24) |
                   (static_cast<_τ_u32>(data[j + 1]) << 16) |
                   (static_cast<_τ_u32>(data[j + 2]) << 8) |
                   static_cast<_τ_u32>(data[j + 3]);
        }
        for (int i = 16; i < 64; ++i) {
            _τ_u32 s0 = _τ_rot(m[i - 15], 7) ^ _τ_rot(m[i - 15], 18) ^ (m[i - 15] >> 3);
            _τ_u32 s1 = _τ_rot(m[i - 2], 17) ^ _τ_rot(m[i - 2], 19) ^ (m[i - 2] >> 10);
            m[i] = m[i - 16] + s0 + m[i - 7] + s1;
        }
        _τ_u32 a = state[0], b = state[1], c = state[2], d = state[3];
        _τ_u32 e = state[4], f = state[5], g = state[6], h = state[7];
        for (int i = 0; i < 64; ++i) {
            _τ_u32 S1 = _τ_rot(e, 6) ^ _τ_rot(e, 11) ^ _τ_rot(e, 25);
            _τ_u32 ch = (e & f) ^ ((~e) & g);
            _τ_u32 t1 = h + S1 + ch + K[i] + m[i];
            _τ_u32 S0 = _τ_rot(a, 2) ^ _τ_rot(a, 13) ^ _τ_rot(a, 22);
            _τ_u32 maj = (a & b) ^ (a & c) ^ (b & c);
            _τ_u32 t2 = S0 + maj;
            h = g; g = f; f = e; e = d + t1;
            d = c; c = b; b = a; a = t1 + t2;
        }
        state[0] += a; state[1] += b; state[2] += c; state[3] += d;
        state[4] += e; state[5] += f; state[6] += g; state[7] += h;
    }

    void update(const _τ_u8* in, _τ_sz len) {
        for (_τ_sz i = 0; i < len; ++i) {
            data[datalen++] = in[i];
            if (datalen == 64) {
                transform();
                bitlen += 512;
                datalen = 0;
            }
        }
    }

    void final(_τ_u8 hash[32]) {
        _τ_sz i = datalen;
        if (datalen < 56) {
            data[i++] = 0x80;
            while (i < 56) data[i++] = 0x00;
        } else {
            data[i++] = 0x80;
            while (i < 64) data[i++] = 0x00;
            transform();
            std::memset(data, 0, 56);
        }
        bitlen += datalen * 8;
        data[63] = static_cast<_τ_u8>(bitlen);
        data[62] = static_cast<_τ_u8>(bitlen >> 8);
        data[61] = static_cast<_τ_u8>(bitlen >> 16);
        data[60] = static_cast<_τ_u8>(bitlen >> 24);
        data[59] = static_cast<_τ_u8>(bitlen >> 32);
        data[58] = static_cast<_τ_u8>(bitlen >> 40);
        data[57] = static_cast<_τ_u8>(bitlen >> 48);
        data[56] = static_cast<_τ_u8>(bitlen >> 56);
        transform();
        for (int j = 0; j < 8; ++j) {
            hash[j * 4 + 0] = static_cast<_τ_u8>((state[j] >> 24) & 0xFF);
            hash[j * 4 + 1] = static_cast<_τ_u8>((state[j] >> 16) & 0xFF);
            hash[j * 4 + 2] = static_cast<_τ_u8>((state[j] >> 8) & 0xFF);
            hash[j * 4 + 3] = static_cast<_τ_u8>(state[j] & 0xFF);
        }
    }
};

static void _τ_hash(const _τ_u8* d, _τ_sz n, _τ_u8 out[32]) {
    _τ_Sha256 ctx;
    ctx.init();
    ctx.update(d, n);
    ctx.final(out);
}

static bool _τ_ct_eq_masked(const _τ_u8 actual[32], const _τ_u8 masked[32], _τ_u8 salt) {
    _τ_u8 expected[32];
    _τ_unmask(masked, 32, salt, expected);
    _τ_u8 diff = 0;
    for (int i = 0; i < 32; ++i) {
        diff |= static_cast<_τ_u8>(actual[i] ^ expected[i]);
    }
    std::memset(expected, 0, 32);
    return diff == 0;
}

static std::string _τ_jstr(JNIEnv* env, jstring js) {
    if (!js) return "";
    const char* p = env->GetStringUTFChars(js, nullptr);
    if (!p) return "";
    std::string s(p);
    env->ReleaseStringUTFChars(js, p);
    return s;
}

static void _τ_lower_ascii(std::string& s) {
    for (char& c : s) {
        if (c >= 'A' && c <= 'Z') c = static_cast<char>(c + 32);
    }
}

static int _τ_probe_env() {
    // 1. Check TracerPid in /proc/self/status
    {
        std::string path = _τ_str(S_PROC_STATUS, sizeof(S_PROC_STATUS), 0x23);
        std::string key = _τ_str(S_TRACER, sizeof(S_TRACER), 0x41);
        FILE* fp = std::fopen(path.c_str(), "r");
        if (fp) {
            char line[256];
            while (std::fgets(line, sizeof(line), fp)) {
                if (std::strncmp(line, key.c_str(), key.size()) == 0) {
                    int pid = std::atoi(line + key.size());
                    if (pid > 0) {
                        std::fclose(fp);
                        return 1;
                    }
                    break;
                }
            }
            std::fclose(fp);
        }
    }

    // 2. Scan /proc/self/maps for instrumentation & suspicious tmp-loaded self lib
    {
        std::string mapsPath = _τ_str(S_PROC_MAPS, sizeof(S_PROC_MAPS), 0x31);
        std::string f1 = _τ_str(S_FRIDA1, sizeof(S_FRIDA1), 0x53);
        std::string f2 = _τ_str(S_FRIDA2, sizeof(S_FRIDA2), 0x61);
        std::string f3 = _τ_str(S_FRIDA3, sizeof(S_FRIDA3), 0x73);
        std::string f4 = _τ_str(S_FRIDA4, sizeof(S_FRIDA4), 0x83);
        std::string f5 = _τ_str(S_FRIDA5, sizeof(S_FRIDA5), 0x91);
        std::string h1 = _τ_str(S_HOOK1, sizeof(S_HOOK1), 0xA7);
        std::string h2 = _τ_str(S_HOOK2, sizeof(S_HOOK2), 0xB9);
        std::string h3 = _τ_str(S_HOOK3, sizeof(S_HOOK3), 0xCB);
        std::string h4 = _τ_str(S_HOOK4, sizeof(S_HOOK4), 0xDD);
        std::string h5 = _τ_str(S_HOOK5, sizeof(S_HOOK5), 0xEF);
        std::string selfLib = _τ_str(S_LIB_SELF, sizeof(S_LIB_SELF), 0xA3);
        std::string tmpDir = _τ_str(S_TMP_DIR, sizeof(S_TMP_DIR), 0xB5);

        FILE* fp = std::fopen(mapsPath.c_str(), "r");
        if (fp) {
            char line[512];
            while (std::fgets(line, sizeof(line), fp)) {
                std::string s(line);
                _τ_lower_ascii(s);
                if (s.find(f1) != std::string::npos ||
                    s.find(f2) != std::string::npos ||
                    s.find(f3) != std::string::npos ||
                    s.find(f4) != std::string::npos ||
                    s.find(f5) != std::string::npos ||
                    s.find(h1) != std::string::npos ||
                    s.find(h2) != std::string::npos ||
                    s.find(h3) != std::string::npos ||
                    s.find(h4) != std::string::npos ||
                    s.find(h5) != std::string::npos) {
                    std::fclose(fp);
                    return 2;
                }
                if (s.find(selfLib) != std::string::npos && s.find(tmpDir) != std::string::npos) {
                    std::fclose(fp);
                    return 3;
                }
            }
            std::fclose(fp);
        }
    }
    return 0;
}

static bool _τ_verify_lut_and_app(
    const std::string& appName,
    const std::string& pkgName,
    const _τ_u8* lut,
    _τ_sz lutLen
) {
    if (!lut || lutLen != 4096) return false;
    _τ_u8 hLut[32], hApp[32], hPkg[32];
    _τ_hash(lut, lutLen, hLut);
    _τ_hash(reinterpret_cast<const _τ_u8*>(appName.data()), appName.size(), hApp);
    _τ_hash(reinterpret_cast<const _τ_u8*>(pkgName.data()), pkgName.size(), hPkg);
    bool ok = _τ_ct_eq_masked(hLut, K_HASH_LUT, 0x4B) &&
              _τ_ct_eq_masked(hApp, K_HASH_APP, 0x5C) &&
              _τ_ct_eq_masked(hPkg, K_HASH_PKG, 0x6D);
    return ok;
}

static void _τ_derive_master(const std::string& appName, const std::string& pkgName, _τ_u8 out[32]) {
    _τ_u8 seed[32];
    _τ_unmask(K_SEED, 32, 0xB3, seed);
    std::string prefix = appName + "::" + pkgName + "::";
    _τ_Sha256 ctx;
    ctx.init();
    ctx.update(reinterpret_cast<const _τ_u8*>(prefix.data()), prefix.size());
    ctx.update(seed, 32);
    ctx.final(out);
    std::memset(seed, 0, 32);
}

static std::vector<_τ_u8> _τ_decode_slot(
    const _τ_u8 master[32],
    const _τ_u8* lut,
    int idx,
    const _τ_u8* maskedRev,
    _τ_sz n,
    _τ_u8 arrSalt
) {
    std::vector<_τ_u8> rev(n);
    _τ_unmask(maskedRev, n, arrSalt, rev.data());

    _τ_u8 subIn[34];
    std::memcpy(subIn, master, 32);
    subIn[32] = static_cast<_τ_u8>(idx & 0xFF);
    subIn[33] = static_cast<_τ_u8>((idx * 31 + 7) & 0xFF);
    _τ_u8 subKey[32];
    _τ_hash(subIn, 34, subKey);

    std::vector<_τ_u8> out(n);
    for (_τ_sz i = 0; i < n; ++i) {
        _τ_u8 v = rev[n - 1 - i];
        int shift = (static_cast<int>(i) * 19 + idx * 11) & 0xFF;
        _τ_u8 x = static_cast<_τ_u8>((v - shift) & 0xFF);
        _τ_u8 keyByte = subKey[i % 32];
        _τ_sz mIdx = (static_cast<_τ_sz>(idx) * 7 + i * 3) % 32;
        _τ_sz lutIdx = (static_cast<_τ_sz>(master[mIdx]) * 17 + i * 131 + static_cast<_τ_sz>(idx) * 59) & 0xFFF;
        out[i] = static_cast<_τ_u8>(x ^ keyByte ^ lut[lutIdx]);
    }
    std::memset(rev.data(), 0, n);
    std::memset(subIn, 0, sizeof(subIn));
    std::memset(subKey, 0, sizeof(subKey));
    return out;
}

static jint JNI_nativeProbe(JNIEnv*, jclass) {
    return static_cast<jint>(_τ_probe_env());
}

static jboolean JNI_nativeVerifyIdentity(
    JNIEnv* env,
    jclass,
    jstring jPkg,
    jstring jApp,
    jstring jDb,
    jstring jAdmin,
    jstring jLangBundle,
    jbyteArray jLut
) {
    if (_τ_probe_env() != 0) return JNI_FALSE;
    if (!jLut) return JNI_FALSE;

    jsize lutLen = env->GetArrayLength(jLut);
    if (lutLen != 4096) return JNI_FALSE;
    std::vector<_τ_u8> lut(4096);
    env->GetByteArrayRegion(jLut, 0, 4096, reinterpret_cast<jbyte*>(lut.data()));

    std::string pkg = _τ_jstr(env, jPkg);
    std::string app = _τ_jstr(env, jApp);
    std::string db = _τ_jstr(env, jDb);
    std::string adm = _τ_jstr(env, jAdmin);
    std::string lng = _τ_jstr(env, jLangBundle);

    if (!_τ_verify_lut_and_app(app, pkg, lut.data(), 4096)) {
        return JNI_FALSE;
    }

    _τ_u8 hDb[32], hAdm[32], hLng[32];
    _τ_hash(reinterpret_cast<const _τ_u8*>(db.data()), db.size(), hDb);
    _τ_hash(reinterpret_cast<const _τ_u8*>(adm.data()), adm.size(), hAdm);
    _τ_hash(reinterpret_cast<const _τ_u8*>(lng.data()), lng.size(), hLng);

    bool ok = _τ_ct_eq_masked(hDb, K_HASH_DB, 0x7E) &&
              _τ_ct_eq_masked(hAdm, K_HASH_ADM, 0x8F) &&
              _τ_ct_eq_masked(hLng, K_HASH_LNG, 0x9A);
    return ok ? JNI_TRUE : JNI_FALSE;
}

static jobjectArray JNI_nativeUnsealEndpoints(
    JNIEnv* env,
    jclass,
    jstring jApp,
    jstring jPkg,
    jbyteArray jLut
) {
    if (_τ_probe_env() != 0 || !jLut) return nullptr;
    jsize lutLen = env->GetArrayLength(jLut);
    if (lutLen != 4096) return nullptr;
    std::vector<_τ_u8> lut(4096);
    env->GetByteArrayRegion(jLut, 0, 4096, reinterpret_cast<jbyte*>(lut.data()));

    std::string app = _τ_jstr(env, jApp);
    std::string pkg = _τ_jstr(env, jPkg);
    if (!_τ_verify_lut_and_app(app, pkg, lut.data(), 4096)) return nullptr;

    _τ_u8 master[32];
    _τ_derive_master(app, pkg, master);

    std::vector<_τ_u8> e0 = _τ_decode_slot(master, lut.data(), 0, K_P0, sizeof(K_P0), 0xC5);
    std::vector<_τ_u8> e1 = _τ_decode_slot(master, lut.data(), 1, K_P1, sizeof(K_P1), 0xD7);
    std::vector<_τ_u8> e2 = _τ_decode_slot(master, lut.data(), 2, K_P2, sizeof(K_P2), 0xE9);
    std::memset(master, 0, 32);

    std::string s0(reinterpret_cast<const char*>(e0.data()), e0.size());
    std::string s1(reinterpret_cast<const char*>(e1.data()), e1.size());
    std::string s2(reinterpret_cast<const char*>(e2.data()), e2.size());
    std::string cmb = s0 + "|" + s1 + "|" + s2;

    _τ_u8 hCmb[32];
    _τ_hash(reinterpret_cast<const _τ_u8*>(cmb.data()), cmb.size(), hCmb);
    if (!_τ_ct_eq_masked(hCmb, K_HASH_CMB, 0xA1)) {
        return nullptr;
    }

    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls) return nullptr;
    jobjectArray arr = env->NewObjectArray(3, strCls, nullptr);
    if (!arr) return nullptr;

    jstring js0 = env->NewStringUTF(s0.c_str());
    jstring js1 = env->NewStringUTF(s1.c_str());
    jstring js2 = env->NewStringUTF(s2.c_str());
    env->SetObjectArrayElement(arr, 0, js0);
    env->SetObjectArrayElement(arr, 1, js1);
    env->SetObjectArrayElement(arr, 2, js2);
    env->DeleteLocalRef(js0);
    env->DeleteLocalRef(js1);
    env->DeleteLocalRef(js2);
    return arr;
}

static jbyteArray JNI_nativeUnsealSlot(
    JNIEnv* env,
    jclass,
    jstring jApp,
    jstring jPkg,
    jbyteArray jLut,
    jint slotIdx
) {
    if (_τ_probe_env() != 0 || !jLut) return nullptr;
    jsize lutLen = env->GetArrayLength(jLut);
    if (lutLen != 4096) return nullptr;
    std::vector<_τ_u8> lut(4096);
    env->GetByteArrayRegion(jLut, 0, 4096, reinterpret_cast<jbyte*>(lut.data()));

    std::string app = _τ_jstr(env, jApp);
    std::string pkg = _τ_jstr(env, jPkg);
    if (!_τ_verify_lut_and_app(app, pkg, lut.data(), 4096)) return nullptr;

    _τ_u8 master[32];
    _τ_derive_master(app, pkg, master);

    std::vector<_τ_u8> decoded;
    if (slotIdx == 3) {
        decoded = _τ_decode_slot(master, lut.data(), 3, K_SA, sizeof(K_SA), 0xF1);
    } else if (slotIdx == 5) {
        decoded = _τ_decode_slot(master, lut.data(), 5, K_SV, sizeof(K_SV), 0x2B);
    } else if (slotIdx == 7) {
        decoded = _τ_decode_slot(master, lut.data(), 7, K_VP, sizeof(K_VP), 0x67);
    } else if (slotIdx == 9) {
        decoded = _τ_decode_slot(master, lut.data(), 9, K_AP, sizeof(K_AP), 0xD3);
    } else {
        std::memset(master, 0, 32);
        return nullptr;
    }
    std::memset(master, 0, 32);

    jbyteArray res = env->NewByteArray(static_cast<jsize>(decoded.size()));
    if (!res) return nullptr;
    env->SetByteArrayRegion(res, 0, static_cast<jsize>(decoded.size()), reinterpret_cast<const jbyte*>(decoded.data()));
    std::memset(decoded.data(), 0, decoded.size());
    return res;
}

} // namespace

extern "C" __attribute__((visibility("default")))
jint JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK || !env) {
        return JNI_ERR;
    }

    std::string clsName = _τ_str(S_CLS_BRIDGE, sizeof(S_CLS_BRIDGE), 0x17);
    jclass cls = env->FindClass(clsName.c_str());
    if (!cls) return JNI_ERR;

    std::string m1 = _τ_str(S_M1, sizeof(S_M1), 0x19);
    std::string s1 = _τ_str(S_S1, sizeof(S_S1), 0x29);
    std::string m2 = _τ_str(S_M2, sizeof(S_M2), 0x39);
    std::string s2 = _τ_str(S_S2, sizeof(S_S2), 0x49);
    std::string m3 = _τ_str(S_M3, sizeof(S_M3), 0x59);
    std::string s3 = _τ_str(S_S3, sizeof(S_S3), 0x69);
    std::string m4 = _τ_str(S_M4, sizeof(S_M4), 0x79);
    std::string s4 = _τ_str(S_S4, sizeof(S_S4), 0x89);

    const JNINativeMethod methods[] = {
        {m1.c_str(), s1.c_str(), reinterpret_cast<void*>(JNI_nativeProbe)},
        {m2.c_str(), s2.c_str(), reinterpret_cast<void*>(JNI_nativeVerifyIdentity)},
        {m3.c_str(), s3.c_str(), reinterpret_cast<void*>(JNI_nativeUnsealEndpoints)},
        {m4.c_str(), s4.c_str(), reinterpret_cast<void*>(JNI_nativeUnsealSlot)},
    };

    if (env->RegisterNatives(cls, methods, sizeof(methods) / sizeof(methods[0])) < 0) {
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
