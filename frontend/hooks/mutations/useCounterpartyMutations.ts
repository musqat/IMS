import { useMutation, useQueryClient } from '@tanstack/react-query';
import { counterpartyApi } from '@/lib/api/counterparty';
import { counterpartyKeys } from '@/hooks/queries/useCounterparties';
import { partnershipKeys } from '@/hooks/queries/usePartnerships';
import { getApiError } from '@/lib/api/client';
import { toast } from 'sonner';

/** 이름만으로 파트너 등록 */
export function useCreateCounterparty() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (name: string) => counterpartyApi.create(name),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: counterpartyKeys.list() });
      toast.success('파트너를 등록했습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '파트너 등록에 실패했습니다.')),
  });
}

export function useRenameCounterparty() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ counterpartyId, name }: { counterpartyId: number; name: string }) =>
      counterpartyApi.rename(counterpartyId, name),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: counterpartyKeys.list() });
      toast.success('이름을 바꿨습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '이름 수정에 실패했습니다.')),
  });
}

export function useDeleteCounterparty() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (counterpartyId: number) => counterpartyApi.remove(counterpartyId),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: counterpartyKeys.list() });
      toast.success('파트너를 삭제했습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '파트너 삭제에 실패했습니다.')),
  });
}

/** 등록만 파트너에게 연결 초대. 보낸 초대 목록에 바로 반영 */
export function useInviteCounterpartyLink() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ counterpartyId, companyCode }: { counterpartyId: number; companyCode: string }) =>
      counterpartyApi.inviteLink(counterpartyId, companyCode),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: partnershipKeys.sent() });
    },
  });
}
