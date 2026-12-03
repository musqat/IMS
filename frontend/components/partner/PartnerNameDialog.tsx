'use client';
import { useState } from 'react';
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogFooter } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { useCreateCounterparty, useRenameCounterparty } from '@/hooks/mutations/useCounterpartyMutations';
import type { CounterpartyResponse } from '@/lib/types';

const MAX_NAME_LENGTH = 100;

interface Props {
  open: boolean;
  onClose: () => void;
  /** 있으면 그 줄의 이름 수정, 없으면 이름만으로 새 등록 */
  partner?: CounterpartyResponse;
}

/** 파트너 이름 입력 창. 새 등록과 이름 수정 겸용 */
export function PartnerNameDialog({ open, onClose, partner }: Props) {
  const [name, setName] = useState(partner?.name ?? '');
  const create = useCreateCounterparty();
  const rename = useRenameCounterparty();
  const isPending = create.isPending || rename.isPending;
  const trimmed = name.trim();

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      if (partner) {
        await rename.mutateAsync({ counterpartyId: partner.id, name: trimmed });
      } else {
        await create.mutateAsync(trimmed);
      }
      onClose();
    } catch {}
  };

  return (
    <Dialog open={open} onOpenChange={(v) => !v && onClose()}>
      <DialogContent className="max-w-sm">
        <DialogHeader>
          <DialogTitle>{partner ? '파트너 이름 수정' : '파트너 등록'}</DialogTitle>
        </DialogHeader>
        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <Label htmlFor="partnerName">이름</Label>
            <Input
              id="partnerName"
              value={name}
              maxLength={MAX_NAME_LENGTH}
              onChange={(e) => setName(e.target.value)}
              placeholder="예: 소매 채널"
            />
            {!partner && (
              <p className="text-xs text-stone-500">
                상대 계정 없이 이름만 올립니다. 입출고의 입고처 · 출고처로 고를 수 있습니다.
              </p>
            )}
          </div>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>취소</Button>
            <Button type="submit" disabled={isPending || trimmed.length === 0}>저장</Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
