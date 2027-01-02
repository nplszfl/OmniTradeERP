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

// ==================== 账户相关 ====================

export interface FinanceAccount {
  id: string
  accountNo: string
  accountName: string
  accountType: string
  bankName: string
  currency: string
  balance: number
  status: number
  isDefault: number
  createTime: string
}

export const financeAccountApi = {
  // 获取账户列表
  getAccounts: () =>
    request.get<any, FinanceAccount[]>('/finance/account/list'),

  // 创建账户
  createAccount: (data: Partial<FinanceAccount>) =>
    request.post<any, FinanceAccount>('/finance/account', data),

  // 更新账户
  updateAccount: (data: Partial<FinanceAccount>) =>
    request.put<any, FinanceAccount>('/finance/account', data),

  // 删除账户
  deleteAccount: (id: string) =>
    request.delete<any, void>(`/finance/account/${id}`),

  // 设置默认账户
  setDefault: (id: string) =>
    request.post<any, void>(`/finance/account/${id}/default`)
}

// ==================== 收支记录相关 ====================

export interface FinanceFlow {
  id: string
  recordNo: string
  type: string
  amount: number
  accountId: string
  accountName: string
  categoryId: string
  categoryName: string
  orderNo: string
  remark: string
  createTime: string
  createBy: string
}

export interface FinanceFlowQuery {
  current: number
  size: number
  accountId?: string
  type?: string
  categoryId?: string
  startDate?: string
  endDate?: string
  keyword?: string
}

export interface FinanceStatistics {
  totalIncome: number
  totalExpense: number
  profit: number
  recordCount: number
}

export interface TrendData {
  date: string
  income: number
  expense: number
}

export interface CategoryData {
  categoryName: string
  amount: number
  type: string
}

export const financeFlowApi = {
  // 获取统计概览
  getStatistics: (params?: { startDate?: string; endDate?: string }) =>
    request.get<any, FinanceStatistics>('/finance/flow/statistics', { params }),

  // 分页查询流水
  getFlows: (params: FinanceFlowQuery) =>
    request.get<any, { current: number; size: number; total: number; records: FinanceFlow[] }>('/finance/flow/list', { params }),

  // 获取流水详情
  getFlowDetail: (id: string) =>
    request.get<any, FinanceFlow>(`/finance/flow/${id}`),

  // 创建流水
  createFlow: (data: Partial<FinanceFlow>) =>
    request.post<any, FinanceFlow>('/finance/flow', data),

  // 更新流水
  updateFlow: (data: Partial<FinanceFlow>) =>
    request.put<any, FinanceFlow>('/finance/flow', data),

  // 删除流水
  deleteFlow: (id: string) =>
    request.delete<any, void>(`/finance/flow/${id}`),

  // 获取趋势数据
  getTrendData: (days: number) =>
    request.get<any, TrendData[]>('/finance/flow/trend', { params: { days } }),

  // 获取分类统计数据
  getCategoryData: (type?: string) =>
    request.get<any, CategoryData[]>('/finance/flow/category', { params: { type } })
}

// ==================== 分类相关 ====================

export interface FinanceCategory {
  id: string
  name: string
  type: string
  parentId: string
  sort: number
  status: number
}

export const financeCategoryApi = {
  // 获取分类列表
  getCategories: (type?: string) =>
    request.get<any, FinanceCategory[]>('/finance/category/list', { params: { type } }),

  // 创建分类
  createCategory: (data: Partial<FinanceCategory>) =>
    request.post<any, FinanceCategory>('/finance/category', data),

  // 更新分类
  updateCategory: (data: Partial<FinanceCategory>) =>
    request.put<any, FinanceCategory>('/finance/category', data),

  // 删除分类
  deleteCategory: (id: string) =>
    request.delete<any, void>(`/finance/category/${id}`)
}

// ==================== 应收应付（2027-01-02 补，issue #12 清单 4） ====================
//
// 📌 后端 `ArpController` 挂在 `/finance/arp/**`，全部用 `Result<T>` 包装 ——
//    用 `unwrap` / `unwrapPage` 解包，与本文件其它接口的解包约定一致。

/** 应收应付单据（字段名与后端 `ArpBillVO` 严格对齐） */
export interface ArpBill {
  id: string
  billNo: string
  direction: string
  directionLabel: string
  partnerType: string
  partnerId: string
  partnerName: string
  orderNo: string
  currency: string
  totalAmount: number
  settledAmount: number
  writtenOffAmount: number
  balance: number
  dueDate: string
  status: string
  statusLabel: string
  overdue: boolean
  overdueDays: number
  remark: string
  createTime: string
}

export interface ArpBillQuery {
  current: number
  size: number
  direction?: string
  partnerType?: string
  partnerId?: string
  status?: string
  dueDateFrom?: string
  dueDateTo?: string
  overdueOnly?: boolean
  keyword?: string
}

export interface ArpBillRequest {
  direction: string
  partnerType: string
  partnerId: string
  partnerName: string
  orderNo?: string
  currency?: string
  totalAmount: number
  dueDate?: string
  remark?: string
}

/** 核销记录（字段名与后端 `ArpSettlementVO` 严格对齐） */
export interface ArpSettlement {
  id: string
  settlementNo: string
  billId: string
  settlementType: string
  settlementTypeLabel: string
  accountId: string | null
  recordId: string | null
  amount: number
  settleTime: string
  reason: string | null
  remark: string | null
  createTime: string
}

export interface ArpSettleRequest {
  accountId?: string
  categoryId?: string
  amount: number
  settleTime?: string
  reason?: string
  remark?: string
}

/** 往来对账结果（字段名与后端 `ArpReconciliationVO` 严格对齐） */
export interface ArpReconciliation {
  partnerType: string
  partnerId: string
  partnerName: string
  startDate: string | null
  endDate: string | null
  billTotal: number
  billSettled: number
  billWrittenOff: number
  billBalance: number
  paymentTotal: number
  writeoffTotal: number
  settlementTotal: number
  difference: number
  matched: boolean
  errors: string[] | null
  billCount: number
  settlementCount: number
}

export const financeArpApi = {
  // 分页查单据
  listBills: (params: ArpBillQuery) =>
    request.get<any, { records: ArpBill[]; total: number }>('/finance/arp/bill/list', { params }),

  // 单据详情
  getBill: (id: string) =>
    request.get<any, ArpBill>(`/finance/arp/bill/${id}`),

  // 创建单据
  createBill: (data: ArpBillRequest) =>
    request.post<any, ArpBill>('/finance/arp/bill', data),

  // 删除单据（已有核销记录的不允许删）
  deleteBill: (id: string) =>
    request.delete<any, void>(`/finance/arp/bill/${id}`),

  // 收付款核销（落流水 + 改账户余额）
  settleByPayment: (billId: string, data: ArpSettleRequest) =>
    request.post<any, ArpSettlement>(`/finance/arp/bill/${billId}/payment`, data),

  // 坏账核销（不动任何资金账户）
  settleByWriteOff: (billId: string, data: ArpSettleRequest) =>
    request.post<any, ArpSettlement>(`/finance/arp/bill/${billId}/writeoff`, data),

  // 撤销核销
  reverseSettlement: (id: string, reason?: string) =>
    request.post<any, void>(`/finance/arp/settlement/${id}/reverse`, null, { params: { reason } }),

  // 某张单据的核销记录
  listSettlements: (billId: string) =>
    request.get<any, ArpSettlement[]>(`/finance/arp/bill/${billId}/settlements`),

  // 往来对账
  reconcile: (params: { partnerType: string; partnerId: string; startDate?: string; endDate?: string }) =>
    request.get<any, ArpReconciliation>('/finance/arp/reconcile', { params })
}
