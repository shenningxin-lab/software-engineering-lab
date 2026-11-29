import { ElMessage } from 'element-plus';
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
  ) {
    super(message);
  }
}
export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers);
  if (options.body) headers.set('Content-Type', 'application/json');
  const token = sessionStorage.getItem('token');
  if (token) headers.set('Authorization', `Bearer ${token}`);
  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, { ...options, headers });
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', '网络连接失败，请重试；重复提交会沿用原幂等键');
  }
  if (!response.ok) {
    let problem: { code?: string; detail?: string } = {};
    try {
      problem = await response.json();
    } catch {
      /* non-JSON upstream */
    }
    if (response.status === 401 && !path.startsWith('/auth/')) {
      sessionStorage.removeItem('token');
      window.dispatchEvent(new Event('auth-expired'));
    }
    throw new ApiError(
      response.status,
      problem.code ?? 'REQUEST_FAILED',
      problem.detail ?? '请求失败，请稍后重试',
    );
  }
  return response.status === 204 ? (undefined as T) : response.json();
}
export const body = (data: unknown) => JSON.stringify(data);
export function query(values: Record<string, unknown>) {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(values))
    if (v !== undefined && v !== null && v !== '') q.set(k, String(v));
  return q.toString();
}
export function showError(error: unknown) {
  ElMessage.error(error instanceof Error ? error.message : '操作失败，请重试');
}
