#ifndef RUSTIFY_IOS_H
#define RUSTIFY_IOS_H

#ifdef __cplusplus
extern "C" {
#endif

/**
 * Invokes a method on the Rustify Rust engine with a JSON-encoded argument object.
 * Returns a heap-allocated UTF-8 JSON envelope:
 *   {"ok":true,"data":...}  or  {"ok":false,"error":"..."}
 * The caller MUST release the returned pointer using rustify_ios_free_string().
 */
char *rustify_ios_call(const char *method, const char *args_json);

/**
 * Frees a UTF-8 string previously returned by rustify_ios_call().
 * Passing NULL is a safe no-op.
 */
void rustify_ios_free_string(char *ptr);

#ifdef __cplusplus
}
#endif

#endif /* RUSTIFY_IOS_H */
