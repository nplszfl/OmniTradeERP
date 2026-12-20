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

export interface Product {
  id: string
  internalSku: string
  productName: string
  brand: string
  category: string
  mainImage: string
  images: string[]
  description: string
  weight: number
  dimensions: string
  costPrice: number
  salePrice: number
  currencyCode: string
  status: number
  createTime: string
  updateTime: string
}

export interface ProductQuery {
  current: number
  size: number
  keyword?: string
  category?: string
  brand?: string
  status?: number
}

export interface PageResult<T> {
  current: number
  size: number
  total: number
  records: T[]
}

export const productApi = {
  // 分页查询商品
  getProducts: (params: ProductQuery) =>
    request.get<any, PageResult<Product>>('/product/list', { params }),

  // 获取商品详情
  getProduct: (id: string) =>
    request.get<any, Product>(`/product/${id}`),

  // 创建商品
  createProduct: (data: Partial<Product>) =>
    request.post<any, Product>('/product', data),

  // 更新商品
  updateProduct: (data: Partial<Product>) =>
    request.put<any, Product>('/product', data),

  // 删除商品
  deleteProduct: (id: string) =>
    request.delete<any, void>(`/product/${id}`),

  // 批量上架
  batchOnShelf: (ids: number[]) =>
    request.post<any, void>('/product/batch/on-shelf', { ids }),

  // 批量下架
  batchOffShelf: (ids: number[]) =>
    request.post<any, void>('/product/batch/off-shelf', { ids })
}