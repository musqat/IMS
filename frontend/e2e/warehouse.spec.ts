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
    await page.getByLabel('파트너 회사').selectOption({ label: partner });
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

/**
 * 파트너 등록과 출고로 DB 변경
 * 파일 안에서 순서대로 실행, 다시 돌릴 때는 새로 만든 DB에서 시작
 */
test.describe('입출고 상대 파트너', () => {
  test.describe.configure({ mode: 'serial' });

  const registered = 'E2E 대리점';
  const typedNew = 'E2E 신규점';

  test.beforeEach(async ({ page }) => {
    await clearSession(page);
  });

  /** 서울 조립창고 상세에서 스마트스피커(F001) 한 개를 출고처와 함께 출고 */
  async function shipOne(page: import('@playwright/test').Page, counterparty: string) {
    await page.goto('/warehouses');
    await page.getByRole('link', { name: '서울 조립창고' }).click();
    await expect(page.getByRole('heading', { name: /서울 조립창고/ })).toBeVisible();

    const item = page.getByRole('row').filter({ hasText: 'F001' });
    await item.getByRole('button', { name: '출고' }).click();
    await page.getByLabel('출고 수량').fill('1');
    await page.getByLabel('출고처 (선택)').fill(counterparty);
    return item;
  }

  test('이름만 등록한 파트너를 출고처로 고르면 이력과 분석에 그 이름으로 나온다', async ({ page }) => {
    await login(page, ACCOUNTS.a);

    // 계정 없는 상대를 이름만으로 등록
    await page.goto('/partners');
    await page.getByRole('button', { name: '파트너 등록' }).click();
    await page.getByRole('textbox', { name: '이름' }).fill(registered);
    await page.getByRole('button', { name: '저장' }).click();
    const partner = page.locator('[data-testid^="partner-"]').filter({ hasText: registered });
    await expect(partner.getByText('등록만')).toBeVisible();

    // 목록에 있는 이름이라 새 등록 안내 없음
    const item = await shipOne(page, registered);
    await expect(page.getByText(/목록에 없는 이름입니다/)).toHaveCount(0);
    await page.getByRole('dialog').getByRole('button', { name: '출고' }).click();
    await expect(page.getByRole('dialog')).toHaveCount(0);

    // 이력: 소유자 화면이라 출고처가 파트너 목록 링크
    await item.getByRole('button', { name: '이력' }).click();
    await expect(page.getByRole('link', { name: registered })).toBeVisible();

    // 분석: 파트너별 입출고에 그 이름의 줄
    await page.goto('/analytics');
    await page.getByLabel('파트너별 입출고 창고').selectOption({ label: '서울 조립창고' });
    await expect(page.getByRole('row').filter({ hasText: registered })).toBeVisible();
    // 시드의 연결된 파트너도 같은 표
    await expect(page.getByRole('row').filter({ hasText: '이스마트코리아(주)' })).toBeVisible();
  });

  test('목록에 없는 이름을 출고처로 적으면 파트너 목록에 등록만으로 올라간다', async ({ page }) => {
    await login(page, ACCOUNTS.a);

    await shipOne(page, typedNew);
    await expect(page.getByText(/목록에 없는 이름입니다/)).toBeVisible();
    await page.getByRole('dialog').getByRole('button', { name: '출고' }).click();
    await expect(page.getByRole('dialog')).toHaveCount(0);

    await page.goto('/partners');
    const partner = page.locator('[data-testid^="partner-"]').filter({ hasText: typedNew });
    await expect(partner.getByText('등록만')).toBeVisible();
  });

  test('공유받은 화면 - 이력의 출고처는 이름만 보이고 링크가 아니다', async ({ page }) => {
    // B는 A의 서울 조립창고를 VIEW로 공유받은 계정
    await login(page, ACCOUNTS.b);
    await page.goto('/warehouses');
    await page.getByRole('link', { name: '서울 조립창고' }).click();

    await page.getByRole('row').filter({ hasText: 'F001' }).getByRole('button', { name: '이력' }).click();

    await expect(page.getByText(registered)).toBeVisible();
    await expect(page.getByRole('link', { name: registered })).toHaveCount(0);
  });
});
