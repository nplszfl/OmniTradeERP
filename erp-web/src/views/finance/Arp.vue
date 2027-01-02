<template>
  <div class="arp-page">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>应收应付单据</span>
          <div class="header-actions">
            <el-radio-group v-model="filterForm.direction" size="small" @change="handleSearch">
              <el-radio-button label="">全部</el-radio-button>
              <el-radio-button label="receivable">应收</el-radio-button>
              <el-radio-button label="payable">应付</el-radio-button>
            </el-radio-group>
            <el-button type="primary" :icon="Plus" @click="handleAddBill">新增单据</el-button>
          </div>
        </div>
      </template>

      <!-- 筛选 -->
      <div class="filter-section">
        <el-form :inline="true" :model="filterForm">
          <el-form-item label="状态">
            <el-select v-model="filterForm.status" placeholder="全部状态" clearable style="width: 140px">
              <el-option label="未结清" value="open" />
              <el-option label="部分结清" value="partial" />
              <el-option label="已结清" value="settled" />
              <el-option label="已坏账核销" value="written_off" />
            </el-select>
          </el-form-item>
          <el-form-item label="关键词">
            <el-input v-model="filterForm.keyword" placeholder="单据号 / 订单号 / 往来单位" clearable style="width: 240px" />
          </el-form-item>
          <el-form-item>
            <el-checkbox v-model="filterForm.overdueOnly" @change="handleSearch">只看逾期</el-checkbox>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :icon="Search" @click="handleSearch">搜索</el-button>
            <el-button :icon="Refresh" @click="handleReset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-table v-loading="loading" :data="billList" stripe style="width: 100%">
        <el-table-column prop="billNo" label="单据号" width="190" />
        <el-table-column prop="directionLabel" label="方向" width="80">
          <template #default="{ row }">
            <el-tag :type="row.direction === 'receivable' ? 'success' : 'warning'">
              {{ row.directionLabel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="partnerName" label="往来单位" min-width="160" show-overflow-tooltip />
        <el-table-column prop="orderNo" label="关联订单" width="140" show-overflow-tooltip />
        <el-table-column prop="totalAmount" label="总额" width="110" align="right">
          <template #default="{ row }">{{ formatMoney(row.totalAmount, row.currency) }}</template>
        </el-table-column>
        <el-table-column prop="settledAmount" label="已收/付" width="110" align="right">
          <template #default="{ row }">{{ formatMoney(row.settledAmount, row.currency) }}</template>
        </el-table-column>
        <el-table-column prop="writtenOffAmount" label="坏账核销" width="110" align="right">
          <template #default="{ row }">{{ formatMoney(row.writtenOffAmount, row.currency) }}</template>
        </el-table-column>
        <el-table-column prop="balance" label="未结余额" width="120" align="right">
          <template #default="{ row }">
            <span :class="row.balance > 0 ? 'balance-open' : 'balance-clear'">
              {{ formatMoney(row.balance, row.currency) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="dueDate" label="到期日" width="120">
          <template #default="{ row }">
            <span v-if="row.overdue" class="overdue-text">
              {{ row.dueDate }}（逾期 {{ row.overdueDays }} 天）
            </span>
            <span v-else>{{ row.dueDate || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="statusLabel" label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="handleViewSettlements(row)">核销记录</el-button>
            <el-button link type="primary" :disabled="row.balance <= 0" @click="handleSettle(row, 'payment')">收/付款</el-button>
            <el-button link type="warning" :disabled="row.balance <= 0" @click="handleSettle(row, 'writeoff')">坏账</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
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
          @size-change="loadBills"
          @current-change="loadBills"
        />
      </div>
    </el-card>

    <!-- 新增单据 -->
    <el-dialog v-model="billDialogVisible" title="新增应收应付单据" width="560px">
      <el-form ref="billFormRef" :model="billForm" :rules="billFormRules" label-width="110px">
        <el-form-item label="方向" prop="direction">
          <el-radio-group v-model="billForm.direction">
            <el-radio-button label="receivable">应收（客户欠我）</el-radio-button>
            <el-radio-button label="payable">应付（我欠供应商）</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="往来单位" prop="partnerType">
          <el-radio-group v-model="billForm.partnerType">
            <el-radio-button label="customer">客户</el-radio-button>
            <el-radio-button label="supplier">供应商</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="单位 ID" prop="partnerId">
          <el-input-number v-model="billForm.partnerId" :min="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="单位名称" prop="partnerName">
          <el-input v-model="billForm.partnerName" placeholder="如：ACME 跨境贸易" />
        </el-form-item>
        <el-form-item label="单据总额" prop="totalAmount">
          <el-input-number v-model="billForm.totalAmount" :min="0.01" :precision="2" :step="100" style="width: 100%" />
        </el-form-item>
        <el-form-item label="币种">
          <el-select v-model="billForm.currency" style="width: 100%">
            <el-option label="USD" value="USD" />
            <el-option label="CNY" value="CNY" />
            <el-option label="EUR" value="EUR" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联订单">
          <el-input v-model="billForm.orderNo" placeholder="选填" />
        </el-form-item>
        <el-form-item label="到期日">
          <el-date-picker v-model="billForm.dueDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="billForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="billDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleBillSubmit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 核销 -->
    <el-dialog v-model="settleDialogVisible" :title="settleTitle" width="480px">
      <el-alert
        v-if="settleMode === 'writeoff'"
        type="warning"
        :closable="false"
        title="坏账核销不会动任何资金账户，也不产生财务流水 —— 只减单据余额。"
        style="margin-bottom: 14px"
      />
      <el-form ref="settleFormRef" :model="settleForm" :rules="settleFormRules" label-width="100px">
        <el-form-item label="单据">
          <span>{{ currentBill?.billNo }}（未结 {{ formatMoney(currentBill?.balance, currentBill?.currency) }}）</span>
        </el-form-item>
        <el-form-item v-if="settleMode === 'payment'" label="资金账户" prop="accountId">
          <el-select v-model="settleForm.accountId" placeholder="选择账户" style="width: 100%">
            <el-option v-for="acc in accounts" :key="acc.id" :label="acc.accountName" :value="acc.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="核销金额" prop="amount">
          <el-input-number v-model="settleForm.amount" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="settleMode === 'writeoff'" label="核销原因" prop="reason">
          <el-input v-model="settleForm.reason" type="textarea" :rows="2" placeholder="必填，审计依据" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="settleForm.remark" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="settleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSettleSubmit">确认核销</el-button>
      </template>
    </el-dialog>

    <!-- 核销记录 -->
    <el-dialog v-model="settlementDialogVisible" title="核销记录" width="760px">
      <el-table :data="settlementList" stripe size="small">
        <el-table-column prop="settlementNo" label="核销单号" width="190" />
        <el-table-column prop="settlementTypeLabel" label="类型" width="110">
          <template #default="{ row }">
            <el-tag :type="row.settlementType === 'payment' ? 'success' : 'danger'">
              {{ row.settlementTypeLabel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="amount" label="金额" width="110" align="right">
          <template #default="{ row }">{{ formatMoney(row.amount, currentBill?.currency) }}</template>
        </el-table-column>
        <el-table-column prop="settleTime" label="核销时间" width="160">
          <template #default="{ row }">{{ formatTime(row.settleTime) }}</template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="140" show-overflow-tooltip />
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" @click="handleReverse(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!settlementList.length" description="暂无核销记录" />
    </el-dialog>

    <!-- 往来对账 -->
    <el-card shadow="never" style="margin-top: 16px">
      <template #header>
        <div class="card-header">
          <span>往来对账</span>
          <div class="header-actions">
            <el-select v-model="reconForm.partnerType" style="width: 120px">
              <el-option label="客户" value="customer" />
              <el-option label="供应商" value="supplier" />
            </el-select>
            <el-input-number v-model="reconForm.partnerId" :min="1" style="width: 140px" />
            <el-button type="primary" @click="handleReconcile">对账</el-button>
          </div>
        </div>
      </template>

      <el-empty v-if="!reconResult" description="选择往来单位后点「对账」" />
      <template v-else>
        <el-descriptions :column="4" border size="small">
          <el-descriptions-item label="单据总额">{{ formatMoney(reconResult.billTotal) }}</el-descriptions-item>
          <el-descriptions-item label="已收/付">{{ formatMoney(reconResult.billSettled) }}</el-descriptions-item>
          <el-descriptions-item label="坏账核销">{{ formatMoney(reconResult.billWrittenOff) }}</el-descriptions-item>
          <el-descriptions-item label="未结余额">{{ formatMoney(reconResult.billBalance) }}</el-descriptions-item>
          <el-descriptions-item label="核销表实收付">{{ formatMoney(reconResult.paymentTotal) }}</el-descriptions-item>
          <el-descriptions-item label="核销表坏账">{{ formatMoney(reconResult.writeoffTotal) }}</el-descriptions-item>
          <el-descriptions-item label="差额">
            <span :class="reconResult.matched ? 'balance-clear' : 'overdue-text'">
              {{ formatMoney(reconResult.difference) }}
            </span>
          </el-descriptions-item>
          <el-descriptions-item label="结论">
            <el-tag :type="reconResult.matched ? 'success' : 'danger'">
              {{ reconResult.matched ? '一致' : '不一致' }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-if="reconResult.errors && reconResult.errors.length"
          type="error"
          :closable="false"
          style="margin-top: 12px"
          :title="`发现 ${reconResult.errors.length} 处不一致`"
        >
          <ul class="error-list">
            <li v-for="(e, i) in reconResult.errors" :key="i">{{ e }}</li>
          </ul>
        </el-alert>
      </template>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { Plus, Search, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import dayjs from 'dayjs'
import {
  financeArpApi, financeAccountApi,
  type ArpBill, type ArpSettlement, type ArpReconciliation, type FinanceAccount
} from '@/api/finance'
import { unwrap, unwrapPage } from '@/utils/response'

const loading = ref(false)
const submitLoading = ref(false)
const billList = ref<ArpBill[]>([])
const accounts = ref<FinanceAccount[]>([])
const settlementList = ref<ArpSettlement[]>([])
const reconResult = ref<ArpReconciliation | null>(null)
const currentBill = ref<ArpBill | null>(null)

const pagination = reactive({ current: 1, size: 20, total: 0 })

const filterForm = reactive({
  direction: '',
  status: '',
  keyword: '',
  overdueOnly: false
})

// ---------- 新增单据 ----------
const billDialogVisible = ref(false)
const billFormRef = ref()
const billForm = reactive({
  direction: 'receivable',
  partnerType: 'customer',
  partnerId: 1,
  partnerName: '',
  totalAmount: 0,
  currency: 'USD',
  orderNo: '',
  dueDate: '',
  remark: ''
})
const billFormRules = {
  direction: [{ required: true, message: '请选择方向', trigger: 'change' }],
  partnerType: [{ required: true, message: '请选择往来单位类型', trigger: 'change' }],
  partnerId: [{ required: true, message: '请输入单位 ID', trigger: 'blur' }],
  partnerName: [{ required: true, message: '请输入单位名称', trigger: 'blur' }],
  totalAmount: [{ required: true, message: '请输入单据总额', trigger: 'blur' }]
}

// ---------- 核销 ----------
const settleDialogVisible = ref(false)
const settleFormRef = ref()
const settleMode = ref<'payment' | 'writeoff'>('payment')
const settleForm = reactive({
  accountId: undefined as string | undefined,
  amount: 0,
  reason: '',
  remark: ''
})
const settleFormRules = {
  accountId: [{ required: true, message: '请选择资金账户', trigger: 'change' }],
  amount: [{ required: true, message: '请输入核销金额', trigger: 'blur' }],
  reason: [{ required: true, message: '坏账核销必须填写原因', trigger: 'blur' }]
}
const settleTitle = ref('核销')

// ---------- 核销记录 ----------
const settlementDialogVisible = ref(false)

// ---------- 对账 ----------
const reconForm = reactive({ partnerType: 'customer', partnerId: 1 })

// ---------- 加载 ----------
const loadBills = async () => {
  loading.value = true
  try {
    const res = await financeArpApi.listBills({
      current: pagination.current,
      size: pagination.size,
      direction: filterForm.direction || undefined,
      status: filterForm.status || undefined,
      keyword: filterForm.keyword || undefined,
      overdueOnly: filterForm.overdueOnly || undefined
    })
    const pageData = unwrapPage<ArpBill>(res)
    billList.value = pageData.records
    pagination.total = pageData.total
  } catch (error) {
    console.error('加载应收应付单据失败:', error)
  } finally {
    loading.value = false
  }
}

const loadAccounts = async () => {
  try {
    accounts.value = (await financeAccountApi.getAccounts()) || []
  } catch (error) {
    console.error('加载账户失败:', error)
  }
}

const handleSearch = () => {
  pagination.current = 1
  loadBills()
}

const handleReset = () => {
  filterForm.direction = ''
  filterForm.status = ''
  filterForm.keyword = ''
  filterForm.overdueOnly = false
  handleSearch()
}

// ---------- 单据操作 ----------
const handleAddBill = () => {
  billForm.direction = 'receivable'
  billForm.partnerType = 'customer'
  billForm.partnerId = 1
  billForm.partnerName = ''
  billForm.totalAmount = 0
  billForm.currency = 'USD'
  billForm.orderNo = ''
  billForm.dueDate = ''
  billForm.remark = ''
  billDialogVisible.value = true
}

const handleBillSubmit = async () => {
  const valid = await billFormRef.value?.validate().catch(() => false)
  if (!valid) return

  submitLoading.value = true
  try {
    // 📌 **partnerId 必须 String() 转**：`el-input-number` 绑出来的是 number，
    //    而 `ArpBillRequest.partnerId` 声明成 string —— 后端 Long id 统一序列化成
    //    字符串（`check-id-precision.py` 守这条，number 会丢 19 位雪花 ID 的精度）。
    //    这里与 `handleReconcile` 里的 `String(reconForm.partnerId)` 保持同一写法。
    await financeArpApi.createBill({
      ...billForm,
      partnerId: String(billForm.partnerId)
    })
    ElMessage.success('创建成功')
    billDialogVisible.value = false
    loadBills()
  } catch (error) {
    console.error('创建单据失败:', error)
  } finally {
    submitLoading.value = false
  }
}

const handleDelete = (row: ArpBill) => {
  ElMessageBox.confirm(`确定删除单据 ${row.billNo}？已有核销记录的单据删不掉。`, '提示', {
    type: 'warning'
  }).then(async () => {
    try {
      await financeArpApi.deleteBill(row.id)
      ElMessage.success('删除成功')
      loadBills()
    } catch (error) {
      console.error('删除单据失败:', error)
    }
  }).catch(() => {})
}

// ---------- 核销 ----------
const handleSettle = (row: ArpBill, mode: 'payment' | 'writeoff') => {
  currentBill.value = row
  settleMode.value = mode
  settleTitle.value = mode === 'payment' ? '收付款核销' : '坏账核销'
  settleForm.accountId = undefined
  settleForm.amount = row.balance
  settleForm.reason = ''
  settleForm.remark = ''
  settleDialogVisible.value = true
}

const handleSettleSubmit = async () => {
  if (!currentBill.value) return
  const valid = await settleFormRef.value?.validate().catch(() => false)
  if (!valid) return

  submitLoading.value = true
  try {
    if (settleMode.value === 'payment') {
      await financeArpApi.settleByPayment(currentBill.value.id, {
        accountId: settleForm.accountId,
        amount: settleForm.amount,
        remark: settleForm.remark || undefined
      })
      ElMessage.success('收付款核销成功')
    } else {
      await financeArpApi.settleByWriteOff(currentBill.value.id, {
        amount: settleForm.amount,
        reason: settleForm.reason,
        remark: settleForm.remark || undefined
      })
      ElMessage.success('坏账核销成功')
    }
    settleDialogVisible.value = false
    loadBills()
    loadAccounts()
  } catch (error) {
    console.error('核销失败:', error)
  } finally {
    submitLoading.value = false
  }
}

// ---------- 核销记录 ----------
const handleViewSettlements = async (row: ArpBill) => {
  // 📌 **必须重拉单据**，不能直接用列表里的 row ——
  //    列表是上次 loadBills 的快照，而核销/撤销之后 balance 已经变了。
  //    弹窗里显示陈旧余额 = 用户以为还能核销 1000，其实只剩 200。
  try {
    const fresh = await financeArpApi.getBill(row.id)
    currentBill.value = unwrap<ArpBill>(fresh) || row
    const res = await financeArpApi.listSettlements(row.id)
    settlementList.value = unwrap<ArpSettlement[]>(res) || []
    settlementDialogVisible.value = true
  } catch (error) {
    console.error('加载核销记录失败:', error)
  }
}

const handleReverse = (row: ArpSettlement) => {
  ElMessageBox.prompt('请输入撤销原因', '撤销核销', {
    confirmButtonText: '确认撤销',
    cancelButtonText: '取消',
    inputPattern: /\S+/,
    inputErrorMessage: '撤销原因不能为空'
  }).then(async ({ value }) => {
    try {
      await financeArpApi.reverseSettlement(row.id, value)
      ElMessage.success('撤销成功')
      if (currentBill.value) {
        const res = await financeArpApi.listSettlements(currentBill.value.id)
        settlementList.value = unwrap<ArpSettlement[]>(res) || []
      }
      loadBills()
      loadAccounts()
    } catch (error) {
      console.error('撤销核销失败:', error)
    }
  }).catch(() => {})
}

// ---------- 对账 ----------
const handleReconcile = async () => {
  try {
    const res = await financeArpApi.reconcile({
      partnerType: reconForm.partnerType,
      partnerId: String(reconForm.partnerId)
    })
    reconResult.value = unwrap<ArpReconciliation>(res)
  } catch (error) {
    console.error('往来对账失败:', error)
  }
}

// ---------- 工具 ----------
const formatMoney = (amount?: number, currency?: string) => {
  if (amount === undefined || amount === null) return '-'
  return `${currency || ''} ${Number(amount).toLocaleString('zh-CN', {
    minimumFractionDigits: 2, maximumFractionDigits: 2
  })}`
}

const formatTime = (time?: string) => (time ? dayjs(time).format('YYYY-MM-DD HH:mm') : '-')

const statusTag = (status: string) => {
  if (status === 'settled') return 'success'
  if (status === 'written_off') return 'danger'
  if (status === 'partial') return 'warning'
  return 'info'
}

onMounted(() => {
  loadAccounts()
  loadBills()
})
</script>

<style scoped>
.arp-page {
  padding: 20px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-section {
  margin-bottom: 12px;
}

.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.balance-open {
  color: #e6a23c;
  font-weight: 600;
}

.balance-clear {
  color: #67c23a;
}

.overdue-text {
  color: #f56c6c;
}

.error-list {
  margin: 6px 0 0;
  padding-left: 18px;
  font-size: 12px;
}
</style>
