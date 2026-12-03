'use client';
import { useState } from 'react';
import { useReceivedInvites, useSentInvites } from '@/hooks/queries/usePartnerships';
import { useCounterparties } from '@/hooks/queries/useCounterparties';
import { PartnerList } from '@/components/partner/PartnerList';
import { InviteInbox } from '@/components/partner/InviteInbox';
import { InviteDialog } from '@/components/partner/InviteDialog';
import { PartnerNameDialog } from '@/components/partner/PartnerNameDialog';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { isQueryFailed } from '@/lib/utils/queryState';
import { Plus, UserPlus } from 'lucide-react';

export default function PartnersPage() {
  const partnersQuery = useCounterparties();
  const receivedQuery = useReceivedInvites();
  const sentQuery = useSentInvites();

  const [inviteOpen, setInviteOpen] = useState(false);
  const [registerOpen, setRegisterOpen] = useState(false);

  // 초대 조회가 실패하면 빈 목록과 구분이 안 된다.
  const invitesFailed = isQueryFailed(receivedQuery) || isQueryFailed(sentQuery);

  const retryInvites = () => {
    receivedQuery.refetch();
    sentQuery.refetch();
  };

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-stone-900">파트너</h1>
        <div className="flex items-center gap-2">
          {/* 계정이 없는 상대는 이름만 등록, 계정이 있는 상대는 회사 코드로 초대 */}
          <Button variant="outline" onClick={() => setRegisterOpen(true)}>
            <Plus className="h-4 w-4 mr-2" />
            파트너 등록
          </Button>
          <Button onClick={() => setInviteOpen(true)}>
            <UserPlus className="h-4 w-4 mr-2" />
            파트너 초대
          </Button>
        </div>
      </div>

      {invitesFailed ? (
        <Card className="border-stone-200 mb-6">
          <CardContent className="pt-6">
            <ErrorState
              message="초대 목록을 불러오지 못했습니다."
              onRetry={retryInvites}
            />
          </CardContent>
        </Card>
      ) : (
        <>
          {/* 받은 초대를 위에 둔다. 수락은 상대가 기다리는 동작이라 파트너 목록보다 급하다 */}
          <InviteInbox direction="received" invites={receivedQuery.data ?? []} />
          <InviteInbox direction="sent" invites={sentQuery.data ?? []} />
        </>
      )}

      {isQueryFailed(partnersQuery) ? (
        <Card className="border-stone-200">
          <CardContent className="pt-6">
            <ErrorState
              message="파트너 목록을 불러오지 못했습니다."
              onRetry={() => partnersQuery.refetch()}
            />
          </CardContent>
        </Card>
      ) : partnersQuery.isLoading ? (
        <div>
          <Skeleton className="h-6 w-24 mb-3" />
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
            {Array.from({ length: 4 }).map((_, i) => (
              <Skeleton key={i} className="h-16 w-full" />
            ))}
          </div>
        </div>
      ) : (
        <PartnerList title="내 파트너사" partners={partnersQuery.data ?? []} />
      )}

      <InviteDialog open={inviteOpen} onClose={() => setInviteOpen(false)} />
      {registerOpen && <PartnerNameDialog open onClose={() => setRegisterOpen(false)} />}
    </div>
  );
}
