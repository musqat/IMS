'use client';
import { useState } from 'react';
import { Card, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Pencil, Building2, Unlink, Trash2, Link2 } from 'lucide-react';
import { PartnerNameDialog } from './PartnerNameDialog';
import { InviteDialog } from './InviteDialog';
import type { CounterpartyResponse } from '@/lib/types';
import { useRemovePartnership } from '@/hooks/mutations/usePartnershipMutations';
import { useDeleteCounterparty } from '@/hooks/mutations/useCounterpartyMutations';
import { useConfirm } from '@/components/common/ConfirmProvider';

interface Props {
  title: string;
  partners: CounterpartyResponse[];
}

/** 파트너 목록. 줄마다 등록만 · 연결됨 상태와 그 상태에서 할 수 있는 동작 */
export function PartnerList({ title, partners }: Props) {
  const [renaming, setRenaming] = useState<CounterpartyResponse | null>(null);
  const [linking, setLinking] = useState<CounterpartyResponse | null>(null);
  const { mutate: removePartnership, isPending: isRemoving } = useRemovePartnership();
  const { mutate: deletePartner, isPending: isDeleting } = useDeleteCounterparty();
  const confirm = useConfirm();

  return (
    <div>
      <h2 className="text-lg font-semibold text-stone-800 mb-3">{title}</h2>
      {partners.length === 0 ? (
        <p className="text-stone-500 text-sm">파트너가 없습니다.</p>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
          {partners.map((p) => (
            <Card key={p.id} className="border-stone-200" data-testid={`partner-${p.id}`}>
              <CardContent className="p-4 flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <Building2 className="h-5 w-5 text-stone-400" />
                  <div>
                    <div className="flex items-center gap-2">
                      <p className="font-medium text-stone-900">{p.name}</p>
                      {p.linked ? (
                        <Badge variant="secondary">연결됨</Badge>
                      ) : (
                        <Badge variant="outline">등록만</Badge>
                      )}
                    </div>
                    {p.linked && p.linkedCompanyName !== p.name && (
                      <p className="text-xs text-stone-400">{p.linkedCompanyName}</p>
                    )}
                  </div>
                </div>
                <div className="flex items-center gap-1">
                  {!p.linked && (
                    <Button size="sm" variant="ghost" onClick={() => setLinking(p)}>
                      <Link2 className="h-4 w-4 mr-1" />
                      연결 초대
                    </Button>
                  )}
                  <Button size="sm" variant="ghost" aria-label="이름 수정" onClick={() => setRenaming(p)}>
                    <Pencil className="h-4 w-4" />
                  </Button>
                  {p.linked ? (
                    <Button
                      size="sm"
                      variant="ghost"
                      aria-label="파트너십 해제"
                      className="text-rose-500 hover:text-rose-600 hover:bg-rose-50"
                      disabled={isRemoving}
                      onClick={async () => {
                        const ok = await confirm({
                          title: `${p.name}과의 파트너십을 해제하시겠습니까?`,
                          description: '공유 중인 창고 접근 권한도 함께 사라집니다. 목록에는 등록만 상태로 남습니다.',
                          confirmLabel: '해제',
                          destructive: true,
                        });
                        if (ok && p.partnershipId !== null) removePartnership(p.partnershipId);
                      }}
                    >
                      <Unlink className="h-4 w-4" />
                    </Button>
                  ) : (
                    <Button
                      size="sm"
                      variant="ghost"
                      aria-label="파트너 삭제"
                      className="text-rose-500 hover:text-rose-600 hover:bg-rose-50"
                      disabled={isDeleting}
                      onClick={async () => {
                        const ok = await confirm({
                          title: `${p.name}을(를) 목록에서 삭제하시겠습니까?`,
                          description: '입출고 이력에 쓴 파트너는 삭제할 수 없습니다.',
                          confirmLabel: '삭제',
                          destructive: true,
                        });
                        if (ok) deletePartner(p.id);
                      }}
                    >
                      <Trash2 className="h-4 w-4" />
                    </Button>
                  )}
                </div>
              </CardContent>
            </Card>
          ))}
        </div>
      )}

      {renaming && <PartnerNameDialog open onClose={() => setRenaming(null)} partner={renaming} />}
      {linking && <InviteDialog open onClose={() => setLinking(null)} partner={linking} />}
    </div>
  );
}
