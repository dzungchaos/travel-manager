/**
 * Extracts a human-readable, Vietnamese error message from an axios error for display via
 * antd's `message.error(...)`. Used in nearly every submit/load handler across the app instead
 * of showing a raw exception or a generic message with no context.
 * @param {*} error - typically an axios error; reads `error.response.data.message` (the
 *   backend's `GlobalExceptionHandler`-shaped error body).
 * @param {string} [fallback="Đã có lỗi xảy ra, vui lòng thử lại"] - shown when the backend
 *   didn't return a `message` (network failure, unexpected error shape, etc.).
 * @returns {string}
 */
export function extractErrorMessage(error, fallback = "Đã có lỗi xảy ra, vui lòng thử lại") {
  return error?.response?.data?.message || fallback;
}
