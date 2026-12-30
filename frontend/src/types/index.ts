export type Role = 'SUPER_ADMIN' | 'CENTER_ADMIN' | 'RECEPTIONIST' | 'TECHNICIAN' | 'RADIOLOGIST' | 'REPORT_APPROVER' | 'BRANCH_ADMIN'

export type Modality = 'CT' | 'MRI' | 'XRAY' | 'USG' | 'PET' | 'MAMMOGRAPHY' | 'FLUOROSCOPY' | 'NUCLEAR_MEDICINE'

export type StudyStatus =
  | 'REGISTERED' | 'BILLED' | 'READY_FOR_SCAN' | 'SCAN_COMPLETED'
  | 'IMAGE_AVAILABLE' | 'ASSIGNED' | 'REPORT_PENDING' | 'REPORT_COMPLETED'
  | 'APPROVED' | 'DELIVERED'

export type PaymentStatus = 'PENDING' | 'PAID' | 'PARTIAL' | 'REFUNDED' | 'WAIVED'

export type ReportStatus = 'DRAFT' | 'SUBMITTED' | 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED' | 'FINAL'

/** Plan code: TRIAL, STARTER, PROFESSIONAL, ENTERPRISE, CUSTOM or any plan the super admin creates */
export type CenterPlan = string

export interface SubscriptionPlan {
  code: string
  label: string
  description: string | null
  maxStudiesPerMonth: number
  defaultDays: number
  maxRadiologists: number
  maxCenters: number
  monthlyPrice: number
  extraStudyPrice: number
  features: string | null
  active: boolean
  sortOrder: number
  systemPlan: boolean
}

export type SubscriptionStatus = 'ACTIVE' | 'TRIAL' | 'EXPIRED' | 'SUSPENDED'

export interface AuthUser {
  token: string
  userId: number
  username: string
  fullName: string
  role: Role
  centerId: number | null
  centerName: string | null
  /** Suffix of this center's usernames, e.g. "sunrise" */
  centerCode?: string | null
  requireReportApproval: boolean | null
  workstationEnabled?: boolean | null
  /** Branch the user works at; null = all branches */
  branchId?: number | null
  branchName?: string | null
}

export interface Patient {
  id: number
  patientCode: string
  fullName: string
  dateOfBirth: string | null
  age: number | null
  gender: string | null
  mobile: string
  email: string | null
  address: string | null
  referringDoctor: string | null
  centerId: number
  centerName: string
  createdAt: string
}

export interface BillingInfo {
  id: number
  studyId: number
  labNo: string
  invoiceNo: string
  testName: string
  amount: number
  discount: number
  tax: number
  netAmount: number
  paymentStatus: PaymentStatus
  paymentMode: string | null
  paymentDate: string | null
  notes: string | null
  createdAt: string
}

export interface Study {
  id: number
  labNo: string
  patientId: number
  patientName: string
  patientCode: string
  centerId: number
  centerName: string
  studyDescription: string
  modality: Modality
  bodyPart: string | null
  clinicalHistory: string | null
  referringDoctor: string | null
  accessionNumber: string
  orthancStudyId: string | null
  studyInstanceUid: string | null
  status: StudyStatus
  assignedDoctorId: number | null
  assignedDoctorName: string | null
  assignedAt: string | null
  createdAt: string
  billing: BillingInfo | null
  /** false = center reports without the DICOM viewer */
  workstationEnabled?: boolean | null
  branchId?: number | null
  branchName?: string | null
  imagesPurgedAt?: string | null
  branchAddress?: string | null
  branchPhone?: string | null
  branchMain?: boolean | null
}

export interface Doctor {
  id: number
  userId: number | null
  name: string
  specialization: string | null
  qualification: string | null
  email: string | null
  phone: string | null
  isActive: boolean
  pendingCases: number
  hasSchedule: boolean
  availableNow: boolean
  todayHours: string | null
  nextAvailable: string | null
  weekly: { dayOfWeek: number; startTime: string; endTime: string }[]
}

export interface Report {
  id: number
  branchId?: number | null
  doctorUserId?: number | null
  doctorHasSignature?: boolean
  studyId: number
  labNo: string
  patientName: string
  studyDescription: string
  doctorId: number
  doctorName: string
  doctorQualification: string | null
  clinicalHistory: string | null
  findings: string | null
  impression: string | null
  conclusion: string | null
  recommendations: string | null
  status: ReportStatus
  submittedAt: string | null
  approvedByName: string | null
  approvedAt: string | null
  rejectionReason: string | null
  pdfUrl: string | null
  createdAt: string
  updatedAt: string
  branchName?: string | null
  branchAddress?: string | null
  branchPhone?: string | null
  branchMain?: boolean | null
}

export interface DashboardStats {
  totalPatients: number
  todaysStudies: number
  pendingReports: number
  completedReports: number
  assignedCases: number
  totalStudies: number
  approvedReports: number
}

export interface PageResponse<T> {
  content: T[]
  totalElements: number
  totalPages: number
  size: number
  number: number
}

export interface CenterDetail {
  id: number
  name: string
  address: string | null
  phone: string | null
  email: string | null
  website: string | null
  contactPerson: string | null
  city: string | null
  state: string | null
  pincode: string | null
  logoUrl: string | null
  isActive: boolean
  notes: string | null
  plan: CenterPlan
  subscriptionStatus: SubscriptionStatus
  planStartDate: string | null
  planEndDate: string | null
  maxStudiesPerMonth: number
  createdAt: string
  totalPatients: number
  totalStudies: number
  totalUsers: number
  monthlyStudies: number
  workstationEnabled?: boolean | null
  extraStudiesThisMonth?: number
  extraChargesThisMonth?: number
  extraBranches?: number
  extraRadiologists?: number
  storageRetention?: StorageRetention
  customPlanPrice?: number | null
  customWorkstationPrice?: number | null
  customExtraStudyPrice?: number | null
  customMaxCenters?: number | null
  customMaxRadiologists?: number | null
}

export interface GlobalStats {
  totalCenters: number
  activeCenters: number
  inactiveCenters: number
  expiredSubscriptions: number
  totalPatients: number
  totalStudies: number
  totalUsers: number
  monthlyStudies: number
  trialCenters: number
  starterCenters: number
  professionalCenters: number
  enterpriseCenters: number
}

// ── Subscription plans ─────────────────────────────────────────────────────

export type PlanRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'

export interface PlanRequest {
  id: number
  centerId: number
  centerName: string
  currentPlan: CenterPlan
  requestedPlan: CenterPlan
  currentPlanLabel?: string
  requestedPlanLabel?: string
  currentWorkstation: boolean | null
  requestedWorkstation: boolean | null
  currentExtraBranches: number | null
  requestedExtraBranches: number | null
  currentExtraRadiologists: number | null
  requestedExtraRadiologists: number | null
  currentRetention: StorageRetention | null
  requestedRetention: StorageRetention | null
  requestedStoragePricePerStudy: number | null
  requestedMonthlyPrice: number | null
  approvedAmount: number | null
  oneTimeCharge: number | null
  status: PlanRequestStatus
  note: string | null
  requestedByName: string | null
  adminNote: string | null
  approvedMonths: number | null
  createdAt: string
  reviewedAt: string | null
}

export interface PlanOption {
  plan: CenterPlan
  label: string
  description: string
  maxStudiesPerMonth: number
  monthlyPrice: number
  workstationMonthlyPrice: number
  extraStudyPrice: number
  maxRadiologists: number
  maxCenters: number
  features?: string | null
}

export interface PlanInfo {
  centerId: number
  centerName: string
  plan: CenterPlan
  subscriptionStatus: SubscriptionStatus
  access: 'OK' | 'EXPIRED' | 'BLOCKED'
  planStartDate: string | null
  planEndDate: string | null
  daysLeft: number | null
  maxStudiesPerMonth: number
  workstationEnabled: boolean
  workstationAddonPrice: number
  currentMonthlyPrice: number
  workstationInstallationPrice: number
  maxRadiologists: number
  planRadiologists: number
  extraRadiologists: number
  radiologistsUsed: number
  extraBranches: number
  branchesAllowed: number
  planBranches: number
  branchesUsed: number
  extraCenterPrice: number
  extraRadiologistPrice: number
  storageRetention: StorageRetention
  storageRetentionLabel: string
  storagePricePerStudy: number
  storageChargesThisMonth: number
  retentionOptions: { retention: StorageRetention; label: string; pricePerStudy: number }[]
  studiesThisMonth: number
  limitReached: boolean
  extraStudyPrice: number
  extraStudiesThisMonth: number
  extraChargesThisMonth: number
  pendingRequest: PlanRequest | null
  history: PlanRequest[]
  plans: PlanOption[]
  planLabel: string
  planDescription: string | null
  planMonthlyPrice: number
  extraRadiologistsMonthly: number
  estimatedThisMonth: number
  oneTimeWorkstation: number
  oneTimeExtraCenters: number
}

/** One invoice row from GET /billing */
export interface BillingRecord {
  id: number
  studyId: number
  labNo: string
  patientName: string | null
  patientCode: string | null
  studyDescription: string | null
  invoiceNo: string
  testName: string | null
  amount: number
  discount: number
  tax: number
  netAmount: number
  paymentStatus: PaymentStatus
  paymentMode: string | null
  paymentDate: string | null
  notes: string | null
  createdAt: string
  branchName?: string | null
}

// ── Deletion ───────────────────────────────────────────────────────────────

export type DeletionTarget = 'PATIENT' | 'STUDY' | 'REPORT'
export type DeletionRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'

export interface DeletionRequestItem {
  id: number
  targetType: DeletionTarget
  targetId: number
  targetLabel: string | null
  reason: string
  status: DeletionRequestStatus
  requestedByName: string | null
  reviewNote: string | null
  reviewedByName: string | null
  branchName: string | null
  /** Who decides it: the branch manager of its branch, or the center admin */
  decidedBy: 'BRANCH_MANAGER' | 'CENTER_ADMIN'
  createdAt: string
  reviewedAt: string | null
}

/** Monthly prices by code: each plan (STARTER…) and each plan's add-on (WORKSTATION_STARTER…) */
export type PriceMap = Record<string, number>

export interface Branch {
  id: number
  name: string
  address: string | null
  phone: string | null
  main: boolean
  active: boolean
  studies: number
}

export type StorageRetention = 'DAYS_10' | 'MONTH_1' | 'MONTH_3' | 'MONTH_6' | 'MONTH_12' | 'MONTH_15' | 'YEAR_1' | 'YEAR_3' | 'YEAR_5'

export const RETENTION_LABEL: Record<StorageRetention, string> = {
  DAYS_10: '10 days', MONTH_1: '1 month', MONTH_3: '3 months', MONTH_6: '6 months', MONTH_12: '12 months', MONTH_15: '15 months',
  YEAR_1: '1 year', YEAR_3: '3 years', YEAR_5: '5 years',
}

/** Storage choices offered now; 10 days are free on every plan. YEAR_* are older options. */
export const RETENTION_OFFERED: StorageRetention[] = ['DAYS_10', 'MONTH_1', 'MONTH_3', 'MONTH_6', 'MONTH_12', 'MONTH_15']

export interface BranchReportRow {
  branchId: number
  branchName: string
  main: boolean
  studies: number
  bills: number
  grossAmount: number
  discount: number
  collection: number
  byPaymentMode: Record<string, number>
}

export interface BranchTestPriceItem {
  testId: number
  testName: string
  modality: string | null
  defaultPrice: number | null
  branchPrice: number | null
}

export interface PlanInvoiceLine {
  description: string
  quantity: number
  rate: number
  amount: number
  oneTime: boolean
}

export interface PlanInvoice {
  id: number
  invoiceNo: string
  centerId: number
  centerName: string
  issueDate: string
  dueDate: string | null
  periodStart: string | null
  periodEnd: string | null
  planLabel: string | null
  source: 'NEW_CENTER' | 'PLAN_CHANGE' | 'RENEWAL' | null
  lines: PlanInvoiceLine[]
  subtotal: number
  taxRate: number | null
  tax: number | null
  total: number
  status: 'UNPAID' | 'PAID' | 'CANCELLED'
  paidAt: string | null
  paymentNote: string | null
  paymentMethod: PaymentMethod | null
  paymentRef: string | null
  paidAmount: number | null
  paidOn: string | null
  recordedBy: string | null
  paymentLinkUrl: string | null
  linkSentAt: string | null
  claimStatus: 'PENDING' | 'REJECTED' | 'ACCEPTED' | null
  claimMethod: PaymentMethod | null
  claimRef: string | null
  claimAmount: number | null
  claimPaidOn: string | null
  claimNote: string | null
  claimAt: string | null
  claimBy: string | null
  claimRejectReason: string | null
  overdue: boolean
}

export type PaymentMethod = 'RAZORPAY' | 'UPI' | 'BANK_TRANSFER' | 'CHEQUE' | 'CASH'

export const PAYMENT_METHOD_LABEL: Record<PaymentMethod, string> = {
  RAZORPAY: 'Online (Razorpay)', UPI: 'UPI', BANK_TRANSFER: 'Bank transfer', CHEQUE: 'Cheque', CASH: 'Cash',
}

export interface CenterPaymentStatus {
  locked: boolean
  lockEnabled?: boolean
  blockingInvoiceId?: number
  blockingInvoiceNo?: string
  blockingDueDate?: string
  blockingAmount?: number
  unpaid?: PlanInvoice[]
  totalDue?: number
  claimGraceDays?: number
  options?: {
    online: boolean
    upiId: string
    upiName: string
    bankDetails: string
    chequePayee: string
    cashNote: string
  }
}
