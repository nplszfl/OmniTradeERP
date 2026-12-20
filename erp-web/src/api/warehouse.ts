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

export interface Warehouse {
  id: string
  warehouseCode: string
  warehouseName: string
  warehouseType: string
  country: string
  province: string
  city: string
  address: string
  contactPerson: string
  contactPhone: string
  email: string
  status: number
  isDefault: number
  createTime: string
  updateTime: string
}

export interface WarehouseLocation {
  id: string
  warehouseId: string
  locationCode: string
  locationType: string
  zone: string
  row: string
  column: string
  level: string
  status: number
}

export const warehouseApi = {
  // 获取启用状态的仓库列表（后端返回裸数组，直接给下拉框用）
  getWarehouses: (params?: { status?: number }) =>
    request.get<any, Warehouse[]>('/warehouse/all', { params }),

  // 分页查询仓库
  getWarehouseList: (params: { current: number; size: number; keyword?: string }) =>
    request.get<any, { current: number; size: number; total: number; records: Warehouse[] }>('/warehouse/list', { params }),

  // 获取仓库详情
  getWarehouse: (id: string) =>
    request.get<any, Warehouse>(`/warehouse/${id}`),

  // 创建仓库
  createWarehouse: (data: Partial<Warehouse>) =>
    request.post<any, Warehouse>('/warehouse', data),

  // 更新仓库
  updateWarehouse: (data: Partial<Warehouse>) =>
    request.put<any, Warehouse>('/warehouse', data),

  // 删除仓库
  deleteWarehouse: (id: string) =>
    request.delete<any, void>(`/warehouse/${id}`),

  // 获取库位列表
  getLocations: (warehouseId: string) =>
    request.get<any, WarehouseLocation[]>(`/warehouse/${warehouseId}/locations`),

  // 创建库位
  createLocation: (data: Partial<WarehouseLocation>) =>
    request.post<any, WarehouseLocation>('/warehouse/location', data),

  // 更新库位
  updateLocation: (data: Partial<WarehouseLocation>) =>
    request.put<any, WarehouseLocation>('/warehouse/location', data),

  // 删除库位
  deleteLocation: (id: string) =>
    request.delete<any, void>(`/warehouse/location/${id}`)
}