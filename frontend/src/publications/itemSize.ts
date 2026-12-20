import { translate } from '../i18n';
import type { ItemSize, Language } from '../types';

export const dimensionFields = ['lengthCm', 'widthCm', 'heightCm'] as const;
export type DimensionValues = Record<(typeof dimensionFields)[number], string>;
export const blankSize = (): DimensionValues => ({ lengthCm: '', widthCm: '', heightCm: '' });

// Move the decimal point as text so stored metre values never pass through binary floats.
export function shiftDecimal(value: string, places: number) {
    const text = String(value).trim().replace(',', '.');
    if (!/^\d+(?:\.\d+)?$/.test(text)) return '';
    const [whole, fraction = ''] = text.split('.');
    const digits = whole + fraction;
    const point = whole.length + places;
    const padded = point < 0 ? '0'.repeat(-point) + digits : digits;
    const index = Math.max(0, point);
    let result =
        index >= padded.length
            ? padded + '0'.repeat(index - padded.length)
            : index === 0
              ? '0.' + padded
              : padded.slice(0, index) + '.' + padded.slice(index);
    result = result.replace(/^0+(?=\d)/, '');
    if (result.includes('.')) {
        let end = result.length;
        while (result[end - 1] === '0') end--;
        if (result[end - 1] === '.') end--;
        result = result.slice(0, end);
    }
    return result;
}

const formNumber = (value: string | number | null | undefined) => {
    const text = value == null ? '' : String(value).trim();
    return (shiftDecimal(text, 0) || text).replace('.', ',');
};

export function dimensionsFrom(item: {
    size?: ItemSize | null;
    lengthM?: string | null;
    widthM?: string | null;
    heightM?: string | null;
    dimensions?: string | null;
}): DimensionValues {
    if (item.size)
        return Object.fromEntries(
            dimensionFields.map((name) => [name, formNumber(item.size![name])]),
        ) as DimensionValues;
    if (item.lengthM != null && item.widthM != null && item.heightM != null)
        return {
            lengthCm: formNumber(shiftDecimal(item.lengthM, 2)),
            widthCm: formNumber(shiftDecimal(item.widthM, 2)),
            heightCm: formNumber(shiftDecimal(item.heightM, 2)),
        };
    const legacy = item.dimensions?.match(
        /^\s*(\d+(?:[.,]\d+)?)\s*[×xх*]\s*(\d+(?:[.,]\d+)?)\s*[×xх*]\s*(\d+(?:[.,]\d+)?)\s*(см|cm|м|m)\s*$/i,
    );
    return legacy
        ? (Object.fromEntries(
              dimensionFields.map((name, i) => [
                  name,
                  formNumber(shiftDecimal(legacy[i + 1], /^(м|m)$/i.test(legacy[4]) ? 2 : 0)),
              ]),
          ) as DimensionValues)
        : blankSize();
}

export function collectSize(values: DimensionValues, cargo = false, legacy = '') {
    const size = Object.fromEntries(
        dimensionFields.map((name) => [name, values[name].trim().replace(',', '.')]),
    ) as DimensionValues;
    const given = dimensionFields.some((name) => !!size[name]);
    const errors: Record<string, string> = {};
    if (given || (cargo && !legacy.trim()))
        for (const name of dimensionFields) {
            const text = size[name];
            if (!text) errors[`size.${name}`] = 'required';
            else if (!/^\d+(?:\.\d+)?$/.test(text)) errors[`size.${name}`] = 'invalid';
            else if (Number(text) < (cargo ? 1 : 0.01) || Number(text) > (cargo ? 3000 : 999999.99))
                errors[`size.${name}`] = 'out_of_range';
            else if (!/^\d+(?:\.\d{1,2})?$/.test(text)) errors[`size.${name}`] = 'invalid_precision';
        }
    return { size: given && !Object.keys(errors).length ? size : null, errors };
}

export function dimensionLabel(
    size: Partial<DimensionValues> | ItemSize | null | undefined,
    language: Language = 'ru',
) {
    const separator = language === 'en' ? '.' : ',';
    return size && dimensionFields.every((name) => size[name] != null && String(size[name]).trim())
        ? dimensionFields
              .map((name) => shiftDecimal(String(size[name]), 0).replace('.', separator))
              .join(' × ') +
              ' ' +
              translate(language, 'itemSize.unit')
        : '';
}
export function itemSizeLabel(item: Parameters<typeof dimensionsFrom>[0], language: Language = 'ru') {
    return dimensionLabel(dimensionsFrom(item), language) || item.dimensions || '';
}
