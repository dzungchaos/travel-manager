export function formatDate(value?: string | null): string {
  if (!value) return "";
  return new Date(value).toLocaleDateString("vi-VN");
}

export function formatDateTime(value?: string | null): string {
  if (!value) return "";
  return new Date(value).toLocaleString("vi-VN");
}
