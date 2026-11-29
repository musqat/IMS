import { test, expect } from '@playwright/test';
import { ACCOUNTS, login, clearSession } from './helpers';

test.describe('창고', () => {
  test.beforeEach(async ({ page }) => {
    await clearSession(page);
  });

  test('목록 - 소유 창고와 공유받은 창고가 나뉘어 보인다', async ({ page }) => {
    await login(page, ACCOUNTS.a);
    await page.goto('/warehouses');

    await expect(page.getByRole('heading', { name: '내 창고' })).toBeVisible();
    await expect(page.getByRole('heading', { name: '공유받은 창고' })).toBeVisible();
    await expect(page.getByRole('link', { name: '서울 조립창고' })).toBeVisible();
  });

  test('상세 - 공유받은 창고도 이름과 재고가 보인다', async ({ page }) => {
    await login(page, ACCOUNTS.a);
    await page.goto('/warehouses');

    await page.getByRole('link', { name: '인천 전자부품창고' }).click();

    await expect(page.getByRole('heading', { name: /인천 전자부품창고/ })).toBeVisible();
    // 재고 목록이 렌더된다. 조회 실패를 "없음"으로 흘리지 않는지 본다
    await expect(page.getByText('등록된 재고가 없습니다')).toHaveCount(0);
  });

  test('VIEW 권한 - 쓰기 버튼이 뜨지 않는다', async ({ page }) => {
    // B는 A의 서울 조립창고를 VIEW로 공유받았다.
    // FULL 권한 배선이 죽어 있던 적이 있어 권한별 차이를 화면에서 확인한다
    await login(page, ACCOUNTS.b);
    await page.goto('/warehouses');

    await page.getByRole('link', { name: '서울 조립창고' }).click();
    await expect(page.getByRole('heading', { name: /서울 조립창고/ })).toBeVisible();

    await expect(page.getByRole('button', { name: '입고' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: '출고' })).toHaveCount(0);
  });

  test('소유자 - 자기 창고에는 쓰기 버튼이 있다', async ({ page }) => {
    await login(page, ACCOUNTS.a);
    await page.goto('/warehouses');

    await page.getByRole('link', { name: '서울 조립창고' }).click();
    await expect(page.getByRole('heading', { name: /서울 조립창고/ })).toBeVisible();

    await expect(page.getByRole('button', { name: '품목 추가' })).toBeVisible();
  });

  test('공유 - 나를 초대한 파트너에게 공유하고 현재 목록에서 회수', async ({ page }) => {
    // 이스마트코리아는 A를 초대한 쪽. 경기 부품창고는 시드에 공유 없음
    const partner = '이스마트코리아(주)';
    const openShareDialog = async () => {
      await page.getByRole('button', { name: '경기 부품창고 메뉴' }).click();
      await page.getByRole('menuitem', { name: '공유 설정' }).click();
      await expect(page.getByRole('heading', { name: '창고 공유' })).toBeVisible();
    };
    await login(page, ACCOUNTS.a);
    await page.goto('/warehouses');

    // 공유
    await openShareDialog();
    await page.getByLabel('파트너 회사').selectOption({ label: `A(조립파트너) (${partner})` });
    await page.getByRole('button', { name: '공유', exact: true }).click();
    await expect(page.getByRole('heading', { name: '창고 공유' })).toHaveCount(0);

    // 현재 목록에서 회수
    await openShareDialog();
    const shared = page.getByRole('listitem').filter({ has: page.getByRole('button', { name: '회수' }) });
    await expect(shared).toContainText(partner);
    await shared.getByRole('button', { name: '회수' }).click();
    await page
      .getByRole('dialog')
      .filter({ hasText: '회수하시겠습니까' })
      .getByRole('button', { name: '회수' })
      .click();

    await expect(page.getByText('공유 중인 파트너가 없습니다.')).toBeVisible();
  });
});
