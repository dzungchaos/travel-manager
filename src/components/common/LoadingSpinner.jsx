import { Spin } from "antd";

export default function LoadingSpinner({ style }) {
  return (
    <div style={{ display: "flex", justifyContent: "center", padding: 32, ...style }}>
      <Spin size="large" />
    </div>
  );
}
