import { Button, Result } from "antd";
import { useNavigate } from "react-router-dom";

/**
 * Catch-all 404 screen — matched by `AppRouter`'s `*` route for any URL that isn't one of the
 * app's known routes. "Về trang chủ" navigates to `/`, which redirects to `/trips` (or `/login`
 * via `ProtectedRoute` if not authenticated).
 */
export default function NotFoundPage() {
  const navigate = useNavigate();
  return (
    <Result
      status="404"
      title="404"
      subTitle="Không tìm thấy trang bạn yêu cầu"
      extra={
        <Button type="primary" onClick={() => navigate("/")}>
          Về trang chủ
        </Button>
      }
    />
  );
}
