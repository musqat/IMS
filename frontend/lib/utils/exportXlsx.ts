import type { Workbook, Worksheet, Style } from 'exceljs';
import type { InventoryExportRow } from '../types';

// ─── 스타일 상수 ──────────────────────────────────────────────
// ExcelJS는 ARGB(알파 2자리 + RGB 6자리)를 쓴다. 앞의 FF가 불투명.
const HEADER_BG = 'FF4F46E5'; // 인디고
const TOTAL_BG  = 'FFE0E7FF'; // 연인디고
const WHITE_BG  = 'FFFFFFFF';
const GRAY_BG   = 'FFF5F5F5';
const LINE      = 'FFD1D5DB';

type Align = 'left' | 'center' | 'right';

const fill = (argb: string): Style['fill'] => ({
  type: 'pattern',
  pattern: 'solid',
  fgColor: { argb },
});

const BORDER: Style['border'] = {
  top:    { style: 'thin', color: { argb: LINE } },
  bottom: { style: 'thin', color: { argb: LINE } },
  left:   { style: 'thin', color: { argb: LINE } },
  right:  { style: 'thin', color: { argb: LINE } },
};

const headerStyle = (horizontal: Align = 'center'): Partial<Style> => ({
  fill: fill(HEADER_BG),
  font: { bold: true, color: { argb: 'FFFFFFFF' }, size: 11 },
  alignment: { horizontal, vertical: 'middle' },
  border: BORDER,
});

const totalStyle = (horizontal: Align = 'right'): Partial<Style> => ({
  fill: fill(TOTAL_BG),
  font: { bold: true, size: 10 },
  alignment: { horizontal, vertical: 'middle' },
  border: BORDER,
});

const dataStyle = (striped: boolean, horizontal: Align = 'right'): Partial<Style> => ({
  fill: fill(striped ? GRAY_BG : WHITE_BG),
  font: { size: 10 },
  alignment: { horizontal, vertical: 'middle' },
  border: BORDER,
});

// ─── 멀티시트 xlsx 다운로드 ──────────────────────────────────
/**
 * exceljs는 번들이 커서 정적 import하면 초기 로딩에 얹힌다.
 * 다운로드 시점에 동적 import해서 export 페이지에서만 받아가게 한다.
 */
export async function downloadXlsx(
  sheets: { rows: InventoryExportRow[]; name: string; absValue?: boolean; group?: PivotGroup }[],
  filename: string,
): Promise<void> {
  const { Workbook: WorkbookCtor } = await import('exceljs');
  const wb: Workbook = new WorkbookCtor();

  sheets.forEach(({ rows, name, absValue = false, group = 'item' }) => {
    buildStyledSheet(wb, name, rows, absValue, group);
  });

  const buffer = await wb.xlsx.writeBuffer();
  saveBlob(
    new Blob([buffer], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    }),
    filename,
  );
}

function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

// ─── 피벗 계산 ────────────────────────────────────────────────
/** 행을 묶는 기준. 품목별이면 품목코드 · 품목명, 파트너별이면 입고처 · 출고처 이름 */
export type PivotGroup = 'item' | 'counterparty';

/** 상대 없이 기록한 입출고를 파트너별 시트에서 묶는 이름 */
export const NO_COUNTERPARTY = '미지정';

export interface Pivot {
  labelHeaders: string[];
  dates: string[];
  lines: { labels: string[]; values: number[]; total: number }[];
  colTotals: number[];
  grandTotal: number;
}

const GROUPS: Record<PivotGroup, { headers: string[]; labelsOf: (r: InventoryExportRow) => string[] }> = {
  item: { headers: ['품목코드', '품목명'], labelsOf: (r) => [r.itemCode, r.itemName] },
  counterparty: { headers: ['파트너'], labelsOf: (r) => [r.counterpartyName ?? NO_COUNTERPARTY] },
};

/**
 * 피벗 변환: 행 = 묶는 기준, 열 = 날짜(오름차순), 값 = delta 합계
 * absValue=true: 출고 · 생산차감처럼 맥락이 분명한 경우 양수로 표시
 */
export function pivotByDate(rows: InventoryExportRow[], group: PivotGroup, absValue: boolean): Pivot {
  const { headers, labelsOf } = GROUPS[group];
  const dates = Array.from(new Set(rows.map((r) => r.date))).sort();

  // 첫 열 값이 행의 키. 입력 순서 유지
  const labelMap = new Map<string, string[]>();
  const dataMap = new Map<string, Map<string, number>>();
  rows.forEach((r) => {
    const labels = labelsOf(r);
    const key = labels[0];
    labelMap.set(key, labels);
    if (!dataMap.has(key)) dataMap.set(key, new Map());
    const byDate = dataMap.get(key)!;
    byDate.set(r.date, (byDate.get(r.date) ?? 0) + r.delta);
  });

  const colTotals: number[] = new Array(dates.length).fill(0);
  const lines = Array.from(labelMap.entries()).map(([key, labels]) => {
    const byDate = dataMap.get(key)!;
    const values = dates.map((date, di) => {
      const raw = byDate.get(date) ?? 0;
      const val = absValue ? Math.abs(raw) : raw;
      colTotals[di] += val;
      return val;
    });
    return { labels, values, total: values.reduce((sum, v) => sum + v, 0) };
  });

  return {
    labelHeaders: headers,
    dates,
    lines,
    colTotals,
    grandTotal: colTotals.reduce((sum, v) => sum + v, 0),
  };
}

// ─── 스타일 적용 피벗 시트 생성 ──────────────────────────────
/** 피벗을 시트로 옮김. 맨 오른쪽 합계 열, 맨 아래 합계 행, 이름 열과 헤더 행 틀 고정 */
function buildStyledSheet(
  wb: Workbook,
  name: string,
  rows: InventoryExportRow[],
  absValue: boolean,
  group: PivotGroup,
): Worksheet {
  const ws = wb.addWorksheet(name);

  if (!rows.length) {
    const cell = ws.getCell(1, 1);
    cell.value = '데이터가 없습니다.';
    cell.style = { font: { italic: true, color: { argb: 'FF9CA3AF' } } };
    return ws;
  }

  const pivot = pivotByDate(rows, group, absValue);
  const labelCount = pivot.labelHeaders.length;
  const firstValueCol = labelCount + 1;
  const totalCol = firstValueCol + pivot.dates.length;
  const labelAlign = (i: number): Align => (labelCount > 1 && i === 0 ? 'center' : 'left');

  // 헤더 행: [이름 열..., ...날짜, 합계]
  pivot.labelHeaders.forEach((label, i) => {
    const cell = ws.getCell(1, i + 1);
    cell.value = label;
    cell.style = headerStyle(labelAlign(i));
  });
  [...pivot.dates, '합계'].forEach((label, i) => {
    const cell = ws.getCell(1, firstValueCol + i);
    cell.value = label;
    cell.style = headerStyle('right');
  });

  // 데이터 행
  pivot.lines.forEach((line, idx) => {
    const rowNo = idx + 2; // 1-based + 헤더 1행
    const striped = idx % 2 === 1;

    line.labels.forEach((label, i) => {
      ws.getCell(rowNo, i + 1).value = label;
      ws.getCell(rowNo, i + 1).style = dataStyle(striped, labelAlign(i));
    });
    line.values.forEach((val, di) => {
      const cell = ws.getCell(rowNo, firstValueCol + di);
      cell.value = val;
      cell.style = dataStyle(striped);
    });
    const totalCell = ws.getCell(rowNo, totalCol);
    totalCell.value = line.total;
    totalCell.style = { ...dataStyle(striped), font: { bold: true, size: 10 } };
  });

  // 합계 행
  const totalRowNo = pivot.lines.length + 2;
  pivot.labelHeaders.forEach((_, i) => {
    ws.getCell(totalRowNo, i + 1).value = i === 0 ? '합계' : '';
    ws.getCell(totalRowNo, i + 1).style = totalStyle(labelAlign(i));
  });
  pivot.colTotals.forEach((val, di) => {
    const cell = ws.getCell(totalRowNo, firstValueCol + di);
    cell.value = val;
    cell.style = totalStyle();
  });
  const grandCell = ws.getCell(totalRowNo, totalCol);
  grandCell.value = pivot.grandTotal;
  grandCell.style = totalStyle();

  // 열 너비 + 틀 고정 (이름 열 + 헤더 1행)
  pivot.labelHeaders.forEach((_, i) => {
    ws.getColumn(i + 1).width = labelCount > 1 && i === 0 ? 14 : 22;
  });
  for (let col = firstValueCol; col <= totalCol; col++) {
    ws.getColumn(col).width = 12;
  }

  ws.views = [{ state: 'frozen', xSplit: labelCount, ySplit: 1 }];

  return ws;
}
