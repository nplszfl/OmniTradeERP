import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api',
  timeout: 10000
})

// 📌 **必须带 token**（2026-12-20 补）：网关现在对所有业务路径做全局 JWT 鉴权
//    （`scripts/check-gateway-authz.py` 守着），不带 token → 401。
//    修复前这些模块只有 response 拦截器 → 订单/财务/库存/客户/供应商/仓库/平台
//    全部匿名可读写；网关一旦加鉴权，这些页面会**全线 401**。
//    📌 范式抄 `api/index.ts` 与 `api/user.ts`（它们早就有这段）。
request.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  response => response.data,
  error => {
    // 📌 **401 要跳登录页**：token 过期/未登录时，用户看着正常页面却什么都干不了，
    //    必须明确告诉他「登录过期了」。与 `api/index.ts` 保持一致。
    if (error.response && error.response.status === 401) {
      if (window.location.pathname !== '/login') {
        localStorage.removeItem('token')
        window.location.href = '/login'
      }
    } else {
      ElMessage.error(error.response?.data?.message || error.message || '请求失败')
    }
    return Promise.reject(error)
  }
)

export interface PlatformConfig {
  id: string
  platform: string
  shopId: string
  shopName: string
  apiBaseUrl: string
  callbackUrl: string
  status: number
  createTime: string
  /**
   * ⚠️ 密钥类字段后端实体（platform/entity/PlatformConfig.java）里**本来就有**，
   *    前端接口漏声明 → 视图里 `data.apiKey` 报 TS2339。
   *    这里按后端实体补齐；后端返回 null 时统一用 undefined。
   */
  apiKey?: string
  apiSecret?: string
  accessToken?: string
  refreshToken?: string
  tokenExpireTime?: string
  remark?: string
  updateTime?: string
}

export const platformApi = {
  // 获取平台配置列表
  getConfigs: () => request.get<any, PlatformConfig[]>('/platform/config/list'),

  // 保存平台配置
  saveConfig: (config: Partial<PlatformConfig>) =>
    request.post('/platform/config', config),

  // 删除平台配置
  deleteConfig: (id: string) => request.delete(`/platform/config/${id}`),

  // 测试连接
  testConnection: (id: string) => request.post(`/platform/config/${id}/test`),

  // 同步订单
  syncOrders: (platform: string, shopId: string) =>
    request.post(`/platform/sync/orders`, { platform, shopId })
}
