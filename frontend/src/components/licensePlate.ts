import { useQuery } from '@tanstack/react-query';
import { request } from '../api';

export interface LicensePlateRules {
    regions: string[];
    legacyRegions: string[];
}

const cyrillic = 'АВЕКМНОРСТУХ';
const latin = 'ABEKMHOPCTYX';
const standard = /^(\d{2})(\d{3})([A-Z]{3})$/;
const legalEntity = /^(\d{2})(\d{3})([A-Z]{2})$/;
const legacy = /^([A-Z])(\d{4})([A-Z]{2})$/;

export function normalizePlate(value: string) {
    return [...value.toUpperCase()]
        .filter((symbol) => !/[\s.-]/.test(symbol))
        .map((symbol) => {
            const index = cyrillic.indexOf(symbol);
            return index >= 0 ? latin[index] : symbol;
        })
        .join('');
}

function group(plate: string, sizes: number[]) {
    const parts: string[] = [];
    let start = 0;
    for (const size of sizes) {
        if (start >= plate.length) break;
        parts.push(plate.slice(start, start + size));
        start += size;
    }
    if (start < plate.length) parts[parts.length - 1] += plate.slice(start);
    return parts.join(' ');
}

export function formatPlateInput(value: string) {
    const plate = normalizePlate(value);
    if (!/^[A-Z0-9]*$/.test(plate)) return value.toUpperCase();
    return /^[A-Z]/.test(plate) ? group(plate, [1, 4, 2]) : group(plate, [2, 3, 3]);
}

export function formatPlate(value: string | null | undefined) {
    if (!value) return '';
    const plate = normalizePlate(value);
    return standard.test(plate) || legalEntity.test(plate) || legacy.test(plate)
        ? formatPlateInput(plate)
        : value;
}

export function plateError(value: string, rules?: LicensePlateRules) {
    const plate = normalizePlate(value);
    if (!plate) return 'required';
    const match = standard.exec(plate) || legalEntity.exec(plate) || legacy.exec(plate);
    if (!match) return 'license_plate_format';
    if (!rules) return null;
    const allowed = legacy.test(plate) ? rules.legacyRegions : rules.regions;
    return allowed.includes(match[1]) ? null : 'license_plate_region';
}

export function useLicensePlateRules() {
    return useQuery({
        queryKey: ['license-plate-rules'],
        queryFn: ({ signal }) => request<LicensePlateRules>('/api/license-plates/rules', { signal }),
        staleTime: 60 * 60 * 1000,
    });
}
