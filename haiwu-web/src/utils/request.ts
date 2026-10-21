import axios from 'axios'
import { ElMessage } from 'element-plus'

export const request = axios.create({
  baseURL: '/api/v1',
  timeout: 8000,
})

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('hw_access_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

request.interceptors.response.use(
  (resp) => {
    const body = resp.data
    if (body && body.code !== 0) {
      ElMessage.error(body.traceId ? `${body.message}（${body.traceId.slice(0, 8)}）` : body.message)
      return Promise.reject(new Error(body.message))
    }
    return body?.data ?? null
  },
  (err) => {
    ElMessage.error('网络异常，请稍后重试')
    return Promise.reject(err)
  },
)

export default request
