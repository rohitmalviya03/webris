import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import { useAuthStore } from './authStore'

/** Branch chosen in the header by users who can see every branch (null = all branches). */
interface BranchState {
  selectedBranchId: number | null
  setSelectedBranchId: (id: number | null) => void
}

export const useBranchStore = create<BranchState>()(
  persist(
    (set) => ({
      selectedBranchId: null,
      setSelectedBranchId: (id) => set({ selectedBranchId: id }),
    }),
    { name: 'ris-branch' }
  )
)

/**
 * Branch to filter lists by. Users bound to a branch always get their own branch
 * (the server enforces it too); others get the header choice, or undefined for all.
 */
export function useBranchFilter(): number | undefined {
  const user = useAuthStore(s => s.user)
  const selected = useBranchStore(s => s.selectedBranchId)
  if (user?.branchId) return user.branchId
  return selected ?? undefined
}
