export function extractErrorMessage(error, fallback = "Đã có lỗi xảy ra, vui lòng thử lại") {
  return error?.response?.data?.message || fallback;
}
