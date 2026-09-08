import { AxiosError } from "axios";

/**
 * The one place this app turns a caught error into user-facing Vietnamese text — used in nearly
 * every screen's `catch` block after an API call. Reads the backend's `{ message }` error body
 * when `error` is an Axios error with a response; anything else (network failure, a thrown
 * `Error`, a non-Axios rejection) falls back to `fallback` rather than leaking a raw stack trace
 * or English exception message to the user.
 */
export function extractErrorMessage(error: unknown, fallback = "Đã có lỗi xảy ra, vui lòng thử lại"): string {
  if (error instanceof AxiosError) {
    return (error.response?.data as { message?: string } | undefined)?.message ?? fallback;
  }
  return fallback;
}
