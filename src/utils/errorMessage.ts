import { AxiosError } from "axios";

export function extractErrorMessage(error: unknown, fallback = "Đã có lỗi xảy ra, vui lòng thử lại"): string {
  if (error instanceof AxiosError) {
    return (error.response?.data as { message?: string } | undefined)?.message ?? fallback;
  }
  return fallback;
}
