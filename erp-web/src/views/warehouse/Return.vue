<template>
  <div class="return-page">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>退货单（销售退货 / 采购退货）</span>
          <el-button type="primary" :icon="Plus" @click="handleAdd">新增退货单</el-button>
        </div>
      </template>

      <!-- 筛选 -->
      <div class="filter-section">
        <el-form :inline="true" :model="filterForm">
          <el-form-item label="类型">
            <el-select v-model="filterForm.returnType" placeholder="全部类型" clearable style="width: 140px">
              <el-option label="销售退货" value="SALES" />
              <el-option label="采购退货" value="PURCHASE" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filterForm.status" placeholder="全部状态" clearable style="width: 140px">
              <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :icon="Search" @click="handleSearch">搜索</el-button>
            <el-button :icon="Refresh" @click="handleReset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-table v-loading="loading" :data="orderList" stripe style="width: 100%">
        <el-table-column prop="returnNo" label="退货单号" width="200" />
        <el-table-column prop="returnType" label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="row.returnType === 'SALES' ? 'warning' : 'primary'">
              {{ typeLabel(row.returnType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="partnerName" label="往来单位" min-width="160" show-overflow-tooltip />
        <el-table-column prop="originalOrderNo" label="原订单号" width="150" show-overflow-tooltip />
        <el-table-column prop="totalQuantity" label="数量" width="80" align="right" />
        <el-table-column prop="refundAmount" label="应退金额" width="120" align="right">
          <template #default="{ row }">{{ formatMoney(row.refundAmount) }}</template>
        </el-table-column>
        <el-table-column prop="refundedAmount" label="已退金额" width="120" align="right">
          <template #default="{ row }">
            <span :class="row.refundedAmount >= row.refundAmount ? 'settled' : 'pending'">
              {{ formatMoney(row.refundedAmount) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="handleView(row)">详情</el-button>
            <el-button v-if="row.status === 'APPLIED'" link type="success" @click="handleApprove(row)">审核</el-button>
            <el-button v-if="row.status === 'APPLIED'" link type="warning" @click="handleReject(row)">驳回</el-button>
            <el-button v-if="row.status === 'APPROVED'" link type="primary" @click="handleReceiveShip(row)">
              {{ row.returnType === 'SALES' ? '收货' : '发货' }}
            </el-button>
            <el-button
              v-if="row.status === 'RECEIVED' || row.status === 'SHIPPED'"
              link type="primary"
              @click="handleRefund(row)"
            >退款</el-button>
            <el-button
              v-if="row.status === 'RECEIVED' || row.status === 'SHIPPED'"
              link type="success"
              @click="handleComplete(row)"
            >完成</el-button>
            <el-button
              v-if="row.status === 'APPLIED' || row.status === 'APPROVED'"
              link type="danger"
              @click="handleCancel(row)"
            >取消</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap">
        <el-pagination
          v-model:current-page="pagination.current"
          v-model:page-size="pagination.size"
          :total="pagination.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @size-change="loadOrders"
          @current-change="loadOrders"
        />
      </div>
    </el-card>

    <!-- 新增退货单 -->
    <el-dialog v-model="createVisible" title="新增退货单" width="820px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="退货类型" prop="returnType">
              <el-radio-group v-model="form.returnType" @change="onTypeChange">
                <el-radio-button label="SALES">销售退货</el-radio-button>
                <el-radio-button label="PURCHASE">采购退货</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="仓库 ID" prop="warehouseId">
              <el-input-number v-model="form.warehouseId" :min="1" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="往来单位" prop="partnerName">
              <el-input v-model="form.partnerName" :placeholder="form.returnType === 'SALES' ? '客户名称' : '供应商名称'" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="原订单号">
              <el-input v-model="form.originalOrderNo" placeholder="选填，退的是哪一单的货" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="退货原因" prop="returnReason">
          <el-input v-model="form.returnReason" type="textarea" :rows="2" placeholder="必填" />
        </el-form-item>
      </el-form>

      <el-divider content-position="left">退货明细</el-divider>
      <el-button size="small" :icon="Plus" @click="addDetail">添加明细行</el-button>
      <el-table :data="details" size="small" style="margin-top: 8px">
        <el-table-column label="商品 ID" width="110">
          <template #default="{ row }">
            <!-- 📌 **id 用 el-input 而不是 el-input-number** ——
                 后端 Long id 序列化成字符串，前端必须用 string 承载
                 （`check-id-precision.py` 守这条；number 会丢 19 位雪花 ID 精度）。 -->
            <el-input v-model="row.productId" size="small" placeholder="商品 ID" />
          </template>
        </el-table-column>
        <el-table-column label="SKU" width="140">
          <template #default="{ row }"><el-input v-model="row.skuCode" size="small" /></template>
        </el-table-column>
        <el-table-column label="退货数量" width="110">
          <template #default="{ row }">
            <el-input-number v-model="row.quantity" :min="1" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="原单数量" width="110">
          <template #default="{ row }">
            <!-- 📌 填了就会校验「退的比买的多」，留空则不拦（由审核人判断） -->
            <el-input-number v-model="row.originalQuantity" :min="0" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="单价" width="120">
          <template #default="{ row }">
            <el-input-number v-model="row.unitPrice" :min="0" :precision="2" size="small" controls-position="right" />
          </template>
        </el-table-column>
        <el-table-column label="商品状况" width="130">
          <template #default="{ row }">
            <el-select v-model="row.itemCondition" size="small">
              <el-option label="完好" value="GOOD" />
              <el-option label="损坏" value="DAMAGED" />
              <el-option label="缺件" value="MISSING_PARTS" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="库位" width="110">
          <template #default="{ row }"><el-input v-model="row.locationCode" size="small" /></template>
        </el-table-column>
        <el-table-column label="小计" width="100" align="right">
          <template #default="{ row }">
            {{ formatMoney((row.quantity || 0) * (row.unitPrice || 0)) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70">
          <template #default="{ $index }">
            <el-button link type="danger" @click="details.splice($index, 1)">删</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!details.length" description="至少需要一条明细" />

      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">提交申请</el-button>
      </template>
    </el-dialog>

    <!-- 详情 -->
    <el-dialog v-model="detailVisible" title="退货单详情" width="860px">
      <el-descriptions v-if="currentOrder" :column="3" border size="small">
        <el-descriptions-item label="退货单号">{{ currentOrder.returnNo }}</el-descriptions-item>
        <el-descriptions-item label="类型">{{ typeLabel(currentOrder.returnType) }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="statusTag(currentOrder.status)">{{ statusLabel(currentOrder.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="往来单位">{{ currentOrder.partnerName }}</el-descriptions-item>
        <el-descriptions-item label="原订单号">{{ currentOrder.originalOrderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="退货原因">{{ currentOrder.returnReason }}</el-descriptions-item>
        <el-descriptions-item label="应退金额">{{ formatMoney(currentOrder.refundAmount) }}</el-descriptions-item>
        <el-descriptions-item label="已退金额">{{ formatMoney(currentOrder.refundedAmount) }}</el-descriptions-item>
        <el-descriptions-item label="剩余待退">
          <span :class="remaining(currentOrder) > 0 ? 'pending' : 'settled'">
            {{ formatMoney(remaining(currentOrder)) }}
          </span>
        </el-descriptions-item>
        <el-descriptions-item label="审核人">{{ currentOrder.approvedBy || '-' }}</el-descriptions-item>
        <el-descriptions-item label="生成入库单">{{ currentOrder.generatedInboundId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="生成出库单">{{ currentOrder.generatedOutboundId || '-' }}</el-descriptions-item>
      </el-descriptions>

      <el-divider content-position="left">明细</el-divider>
      <el-table :data="detailList" size="small">
        <el-table-column prop="skuCode" label="SKU" width="130" />
        <el-table-column prop="productName" label="商品" min-width="140" show-overflow-tooltip />
        <el-table-column prop="quantity" label="退货数量" width="90" align="right" />
        <el-table-column prop="originalQuantity" label="原单数量" width="90" align="right" />
        <el-table-column prop="unitPrice" label="单价" width="100" align="right" />
        <el-table-column prop="refundAmount" label="应退" width="110" align="right">
          <template #default="{ row }">{{ formatMoney(row.refundAmount) }}</template>
        </el-table-column>
        <el-table-column prop="itemCondition" label="状况" width="90">
          <template #default="{ row }">
            <el-tag :type="row.itemCondition === 'GOOD' ? 'success' : 'danger'" size="small">
              {{ conditionLabel(row.itemCondition) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="locationCode" label="库位" width="90" />
      </el-table>
    </el-dialog>

    <!-- 退款 -->
    <el-dialog v-model="refundVisible" title="登记退款" width="460px">
      <el-form :model="refundForm" label-width="100px">
        <el-form-item label="单据">
          <span>{{ currentOrder?.returnNo }}（剩余待退 {{ formatMoney(remaining(currentOrder)) }}）</span>
        </el-form-item>
        <el-form-item label="本次退款">
          <el-input-number v-model="refundForm.amount" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="refundForm.remark" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="refundVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleRefundSubmit">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { Plus, Search, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { warehouseReturnApi, type ReturnOrder, type ReturnDetail } from '@/api/warehouse'
import { unwrap, unwrapPage } from '@/utils/response'

const loading = ref(false)
const submitLoading = ref(false)
const orderList = ref<ReturnOrder[]>([])
const detailList = ref<ReturnDetail[]>([])
const currentOrder = ref<ReturnOrder | null>(null)

const pagination = reactive({ current: 1, size: 20, total: 0 })
const filterForm = reactive({ returnType: '', status: '' })

const statusOptions = [
  { value: 'APPLIED', label: '已申请' },
  { value: 'APPROVED', label: '已审核' },
  { value: 'REJECTED', label: '已驳回' },
  { value: 'RECEIVED', label: '已收货' },
  { value: 'SHIPPED', label: '已发出' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' }
]

// ---------- 新增 ----------
const createVisible = ref(false)
const formRef = ref()
const form = reactive({
  returnType: 'SALES',
  warehouseId: 1,
  partnerName: '',
  originalOrderNo: '',
  returnReason: ''
})
const rules = {
  returnType: [{ required: true, message: '请选择退货类型', trigger: 'change' }],
  warehouseId: [{ required: true, message: '请输入仓库 ID', trigger: 'blur' }],
  partnerName: [{ required: true, message: '请输入往来单位名称', trigger: 'blur' }],
  returnReason: [{ required: true, message: '请输入退货原因', trigger: 'blur' }]
}
/**
 * 明细**表单**行。
 *
 * 📌 **id 字段必须是 `string`** —— 后端把 Long id 序列化成字符串
 * （`check-id-precision.py` 守这条，number 会丢 19 位雪花 ID 的精度）。
 *
 * 📌 **但 `el-input-number` 绑出来的是 number** —— 所以输入框不用它：
 * 改用 `el-input` + `v-model.number` 之外的方式，直接把 id 当字符串输入，
 * 既满足类型又不会丢精度。数量/单价这类**不是 id** 的字段才用 number。
 */
interface DetailForm {
  productId: string
  skuCode: string
  quantity: number
  originalQuantity: number
  unitPrice: number
  itemCondition: string
  locationCode: string
}

const details = ref<DetailForm[]>([])

// ---------- 详情 / 退款 ----------
const detailVisible = ref(false)
const refundVisible = ref(false)
const refundForm = reactive({ amount: 0, remark: '' })

// ---------- 加载 ----------
const loadOrders = async () => {
  loading.value = true
  try {
    const res = await warehouseReturnApi.listReturnOrders({
      current: pagination.current,
      size: pagination.size,
      returnType: filterForm.returnType || undefined,
      status: filterForm.status || undefined
    })
    const pageData = unwrapPage<ReturnOrder>(res)
    orderList.value = pageData.records
    pagination.total = pageData.total
  } catch (error) {
    console.error('加载退货单失败:', error)
  } finally {
    loading.value = false
  }
}

const handleSearch = () => {
  pagination.current = 1
  loadOrders()
}

const handleReset = () => {
  filterForm.returnType = ''
  filterForm.status = ''
  handleSearch()
}

// ---------- 新增 ----------
const handleAdd = () => {
  form.returnType = 'SALES'
  form.warehouseId = 1
  form.partnerName = ''
  form.originalOrderNo = ''
  form.returnReason = ''
  details.value = [{
    productId: '1',
    skuCode: '',
    quantity: 1,
    originalQuantity: 0,
    unitPrice: 0,
    itemCondition: 'GOOD',
    locationCode: ''
  }]
  createVisible.value = true
}

const addDetail = () => {
  details.value.push({
    productId: '1',
    skuCode: '',
    quantity: 1,
    originalQuantity: 0,
    unitPrice: 0,
    itemCondition: 'GOOD',
    locationCode: ''
  })
}

const onTypeChange = () => {
  // 往来单位类型由后端按退货类型推（销售→客户，采购→供应商），前端不用传
}

const handleSubmit = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (!details.value.length) {
    ElMessage.warning('至少需要一条退货明细')
    return
  }

  submitLoading.value = true
  try {
    // 📌 id 类字段一律 String() —— 后端 Long id 序列化成字符串，number 会丢精度
    await warehouseReturnApi.createReturnOrder({
      order: {
        returnType: form.returnType,
        warehouseId: String(form.warehouseId),
        partnerName: form.partnerName,
        originalOrderNo: form.originalOrderNo || undefined,
        returnReason: form.returnReason
      },
      details: details.value.map(d => ({
        productId: d.productId,
        skuCode: d.skuCode || undefined,
        quantity: d.quantity,
        originalQuantity: d.originalQuantity || undefined,
        unitPrice: d.unitPrice,
        itemCondition: d.itemCondition,
        locationCode: d.locationCode || undefined
      }))
    })
    ElMessage.success('退货申请已提交，待审核')
    createVisible.value = false
    loadOrders()
  } catch (error) {
    console.error('创建退货单失败:', error)
  } finally {
    submitLoading.value = false
  }
}

// ---------- 详情 ----------
const handleView = async (row: ReturnOrder) => {
  try {
    // 📌 **必须重拉单据** —— 列表是上次 loadOrders 的快照，
    //    审核/收发货/退款之后状态和余额都变了。
    const fresh = await warehouseReturnApi.getReturnOrder(row.id)
    currentOrder.value = unwrap<ReturnOrder>(fresh) || row
    const res = await warehouseReturnApi.getReturnDetails(row.id)
    detailList.value = unwrap<ReturnDetail[]>(res) || []
    detailVisible.value = true
  } catch (error) {
    console.error('加载退货单详情失败:', error)
  }
}

// ---------- 状态流转 ----------
const handleApprove = (row: ReturnOrder) => {
  ElMessageBox.prompt('请输入审核人', '审核通过', {
    inputPattern: /\S+/,
    inputErrorMessage: '审核人不能为空'
  }).then(async ({ value }) => {
    try {
      await warehouseReturnApi.approve(row.id, value)
      ElMessage.success('审核通过')
      loadOrders()
    } catch (error) {
      console.error('审核失败:', error)
    }
  }).catch(() => {})
}

const handleReject = (row: ReturnOrder) => {
  ElMessageBox.prompt('请输入驳回原因', '审核驳回', {
    inputPattern: /\S+/,
    inputErrorMessage: '驳回原因不能为空'
  }).then(async ({ value }) => {
    try {
      await warehouseReturnApi.reject(row.id, '审核员', value)
      ElMessage.success('已驳回')
      loadOrders()
    } catch (error) {
      console.error('驳回失败:', error)
    }
  }).catch(() => {})
}

const handleReceiveShip = (row: ReturnOrder) => {
  const action = row.returnType === 'SALES' ? '收货（生成入库单，库存增加）' : '发货（生成出库单，库存减少）'
  ElMessageBox.confirm(`确认${action}？这一步会真正改动库存。`, '提示', { type: 'warning' })
    .then(async () => {
      try {
        await warehouseReturnApi.receiveOrShip(row.id)
        ElMessage.success(row.returnType === 'SALES' ? '已收货' : '已发货')
        loadOrders()
      } catch (error) {
        console.error('收发货失败:', error)
      }
    }).catch(() => {})
}

const handleRefund = (row: ReturnOrder) => {
  currentOrder.value = row
  refundForm.amount = remaining(row)
  refundForm.remark = ''
  refundVisible.value = true
}

const handleRefundSubmit = async () => {
  if (!currentOrder.value) return
  submitLoading.value = true
  try {
    await warehouseReturnApi.recordRefund(currentOrder.value.id, {
      amount: refundForm.amount,
      remark: refundForm.remark || undefined
    })
    ElMessage.success('退款已登记')
    refundVisible.value = false
    loadOrders()
  } catch (error) {
    console.error('登记退款失败:', error)
  } finally {
    submitLoading.value = false
  }
}

const handleComplete = (row: ReturnOrder) => {
  ElMessageBox.confirm('确认完成？款项必须已结清，否则会被后端拒绝。', '提示', { type: 'warning' })
    .then(async () => {
      try {
        await warehouseReturnApi.complete(row.id)
        ElMessage.success('退货已完成')
        loadOrders()
      } catch (error) {
        console.error('完成退货失败:', error)
      }
    }).catch(() => {})
}

const handleCancel = (row: ReturnOrder) => {
  ElMessageBox.prompt('请输入取消原因', '取消退货单', {
    inputPattern: /\S+/,
    inputErrorMessage: '取消原因不能为空'
  }).then(async ({ value }) => {
    try {
      await warehouseReturnApi.cancel(row.id, value)
      ElMessage.success('已取消')
      loadOrders()
    } catch (error) {
      console.error('取消失败:', error)
    }
  }).catch(() => {})
}

// ---------- 工具 ----------
const typeLabel = (t: string) => (t === 'SALES' ? '销售退货' : t === 'PURCHASE' ? '采购退货' : t)

const statusLabel = (s: string) => statusOptions.find(o => o.value === s)?.label || s

const statusTag = (s: string) => {
  if (s === 'COMPLETED') return 'success'
  if (s === 'REJECTED' || s === 'CANCELLED') return 'danger'
  if (s === 'APPLIED') return 'info'
  return 'warning'
}

const conditionLabel = (c: string) =>
  ({ GOOD: '完好', DAMAGED: '损坏', MISSING_PARTS: '缺件' } as Record<string, string>)[c] || c

const remaining = (order: ReturnOrder | null) => {
  if (!order) return 0
  return Number(order.refundAmount || 0) - Number(order.refundedAmount || 0)
}

const formatMoney = (v?: number) =>
  v === undefined || v === null
    ? '-'
    : Number(v).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

onMounted(() => {
  loadOrders()
})
</script>

<style scoped>
.return-page {
  padding: 20px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.filter-section {
  margin-bottom: 12px;
}

.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.settled {
  color: #67c23a;
}

.pending {
  color: #e6a23c;
  font-weight: 600;
}
</style>
