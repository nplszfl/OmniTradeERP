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