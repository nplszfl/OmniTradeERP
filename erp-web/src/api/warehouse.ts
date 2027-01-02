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

// ==================== 退货（2027-01-02 补，issue #12 清单 2） ====================
//
// 📌 后端 `ReturnController` 挂在 `/warehouse/return/**`，全部用 `Result<T>` 包装 ——
//    用 `unwrap` / `unwrapPage` 解包，与本文件其它接口的解包约定一致。

/** 退货单（字段名与后端 `ReturnOrder` 实体严格对齐） */
export interface ReturnOrder {
  id: string
  returnNo: string
  returnType: string
  warehouseId: string
  partnerType: string
  partnerId: string | null
  partnerName: string
  originalOrderNo: string | null
  originalOutboundNo: string | null
  originalInboundNo: string | null
  generatedInboundId: string | null
  generatedOutboundId: string | null
  returnReason: string
  totalQuantity: number
  refundAmount: number
  refundedAmount: number
  status: string
  approvedBy: string | null
  approvedTime: string | null
  rejectReason: string | null
  completedTime: string | null
  remark: string | null
  createTime: string
  updateTime: string
}

/** 退货明细（字段名与后端 `ReturnDetail` 实体严格对齐） */
export interface ReturnDetail {
  id: string
  returnOrderId: string
  productId: string
  skuCode: string | null
  productName: string | null
  quantity: number
  originalQuantity: number | null
  unitPrice: number
  refundAmount: number
  locationCode: string | null
  batchNo: string | null
  itemCondition: string
  remark: string | null
  createTime: string
}

export interface ReturnOrderRequest {
  order: Partial<ReturnOrder>
  details: Partial<ReturnDetail>[]
}

export const warehouseReturnApi = {
  // 创建退货单（状态 APPLIED 待审核）
  createReturnOrder: (data: ReturnOrderRequest) =>
    request.post<any, string>('/warehouse/return/orders', data),

  // 退货单详情
  getReturnOrder: (id: string) =>
    request.get<any, ReturnOrder>(`/warehouse/return/orders/${id}`),

  // 分页查退货单
  listReturnOrders: (params: {
    current: number
    size: number
    warehouseId?: string
    returnType?: string
    status?: string
  }) =>
    request.get<any, { records: ReturnOrder[]; total: number }>('/warehouse/return/orders/page', { params }),

  // 退货明细
  getReturnDetails: (id: string) =>
    request.get<any, ReturnDetail[]>(`/warehouse/return/orders/${id}/details`),

  // 审核通过
  approve: (id: string, approver: string) =>
    request.post<any, void>(`/warehouse/return/orders/${id}/approve`, null, { params: { approver } }),

  // 审核驳回
  reject: (id: string, approver: string, rejectReason: string) =>
    request.post<any, void>(`/warehouse/return/orders/${id}/reject`, null, {
      params: { approver, rejectReason }
    }),

  // 收发货（生成出入库单并真正动库存 —— 整个流程里唯一动库存的一步）
  receiveOrShip: (id: string) =>
    request.post<any, string>(`/warehouse/return/orders/${id}/receive-ship`),

  // 登记退款（可分多次）
  recordRefund: (id: string, data: { amount: number; remark?: string }) =>
    request.post<any, void>(`/warehouse/return/orders/${id}/refund`, data),

  // 完成退货（要求已收发货 + 款项结清）
  complete: (id: string) =>
    request.post<any, void>(`/warehouse/return/orders/${id}/complete`),

  // 取消退货单（仅已申请/已审核可取消）
  cancel: (id: string, reason?: string) =>
    request.post<any, void>(`/warehouse/return/orders/${id}/cancel`, null, { params: { reason } })
}
