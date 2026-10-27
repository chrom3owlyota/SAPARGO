import { h, showFieldError } from './ui.js';

export const CARGO_TYPES = ['PORTER', 'GAZELLE', 'TRUCK'];
const VEHICLE_TYPES = ['CAR', 'MINIVAN', ...CARGO_TYPES];
const BODY_TYPES = ['OPEN', 'CLOSED', 'TENT', 'REFRIGERATED', 'OTHER'];

function field(prefix, idPrefix, name, labelKey, control, { wide = false, cargoOnly = false, hintKey } = {}) {
    control.name = `${prefix}${name}`;
    control.id = `${idPrefix}-${name}`;
    control.dataset.name = name;
    const wrapper = h('div', { class: `sg-field${wide ? ' sg-field--wide' : ''}`, 'data-cargo-only': cargoOnly || null, hidden: cargoOnly || null },
        h('label', { class: 'sg-label', for: control.id, i18n: labelKey }),
        control,
        hintKey ? h('p', { class: 'sg-hint', i18n: hintKey }) : null);
    return wrapper;
}

function select(emptyKey, values, keyPrefix, required) {
    return h('select', { class: 'sg-select', required: required || null },
        h('option', { value: '', i18n: emptyKey }),
        values.map(value => h('option', { value, i18n: `${keyPrefix}.${value}` })));
}

function input(type, placeholderKey, attributes = {}) {
    return h('input', { class: 'sg-input', type, 'data-i18n-placeholder': placeholderKey, ...attributes });
}

export function vehicleFields(prefix, idPrefix) {
    const grid = h('div', { class: 'sg-form-grid sg-form-grid--2' },
        field(prefix, idPrefix, 'type', 'vehicle.fields.type',
            select('vehicle.chooseType', VEHICLE_TYPES, 'vehicleType', true), { wide: true }),
        field(prefix, idPrefix, 'brand', 'vehicle.fields.brand',
            input('text', 'vehicle.placeholders.brand', { maxlength: '100', required: true })),
        field(prefix, idPrefix, 'model', 'vehicle.fields.model',
            input('text', 'vehicle.placeholders.model', { maxlength: '100', required: true })),
        field(prefix, idPrefix, 'licensePlate', 'vehicle.fields.licensePlate',
            input('text', 'vehicle.placeholders.licensePlate', { maxlength: '20', autocapitalize: 'characters', required: true })),
        field(prefix, idPrefix, 'color', 'vehicle.fields.color',
            input('text', 'vehicle.placeholders.color', { maxlength: '100', required: true })),
        field(prefix, idPrefix, 'passengerCapacity', 'vehicle.fields.passengerCapacity',
            input('number', 'vehicle.placeholders.passengerCapacity', { inputmode: 'numeric', min: '0', max: '60', step: '1', required: true }),
            { wide: true, hintKey: 'vehicle.passengerCapacityHint' }),
        field(prefix, idPrefix, 'loadCapacityKg', 'vehicle.fields.loadCapacityKg',
            input('number', 'vehicle.placeholders.loadCapacityKg', { inputmode: 'decimal', min: '0.001', max: '999999999.999', step: '0.001' }),
            { cargoOnly: true }),
        field(prefix, idPrefix, 'bodyType', 'vehicle.fields.bodyType',
            select('vehicle.chooseBody', BODY_TYPES, 'bodyType', false), { cargoOnly: true }));
    const typeSelect = grid.querySelector('[data-name="type"]');
    typeSelect.addEventListener('change', () => toggleCargoFields(grid));
    return grid;
}

export function toggleCargoFields(root) {
    const type = root.querySelector('[data-name="type"]').value;
    const cargo = CARGO_TYPES.includes(type);
    root.querySelectorAll('[data-cargo-only]').forEach(item => {
        item.hidden = !cargo;
        item.querySelectorAll('input, select').forEach(control => {
            control.required = cargo;
        });
    });
}

export function fillVehicle(form, prefix, vehicle) {
    const set = (name, value) => {
        form.elements[`${prefix}${name}`].value = value === null || value === undefined ? '' : value;
    };
    set('type', vehicle.type);
    set('brand', vehicle.brand);
    set('model', vehicle.model);
    set('licensePlate', vehicle.licensePlate);
    set('color', vehicle.color);
    set('passengerCapacity', vehicle.passengerCapacity);
    set('loadCapacityKg', vehicle.loadCapacityKg === null ? '' : Number(vehicle.loadCapacityKg));
    set('bodyType', vehicle.bodyType);
    toggleCargoFields(form);
}

export function readVehicle(form, prefix) {
    const value = name => form.elements[`${prefix}${name}`].value.trim();
    const type = value('type');
    const cargo = CARGO_TYPES.includes(type);
    return {
        type,
        brand: value('brand'),
        model: value('model'),
        color: value('color'),
        licensePlate: value('licensePlate').toUpperCase(),
        passengerCapacity: value('passengerCapacity') === '' ? '' : Number(value('passengerCapacity')),
        loadCapacityKg: cargo ? value('loadCapacityKg') : null,
        bodyType: cargo ? value('bodyType') : null
    };
}

export function validateVehicle(form, vehicle, prefix) {
    let valid = true;
    const invalid = (name, code) => {
        showFieldError(form, `${prefix}${name}`, code);
        valid = false;
    };
    if (!vehicle.type) invalid('type', 'required');
    else if (!VEHICLE_TYPES.includes(vehicle.type)) invalid('type', 'invalid');
    ['brand', 'model', 'licensePlate', 'color'].forEach(name => {
        if (!vehicle[name]) invalid(name, 'required');
        else if (vehicle[name].length > (name === 'licensePlate' ? 20 : 100)) invalid(name, 'too_long');
    });
    if (vehicle.passengerCapacity === '') invalid('passengerCapacity', 'required');
    else if (!Number.isInteger(vehicle.passengerCapacity) || vehicle.passengerCapacity < 0 || vehicle.passengerCapacity > 60) {
        invalid('passengerCapacity', 'out_of_range');
    }
    if (CARGO_TYPES.includes(vehicle.type)) {
        if (!vehicle.loadCapacityKg) invalid('loadCapacityKg', 'required');
        else if (!/^(?:0|[1-9]\d{0,8})(?:\.\d{1,3})?$/.test(vehicle.loadCapacityKg) || Number(vehicle.loadCapacityKg) < 0.001) invalid('loadCapacityKg', 'vehicle_load_capacity');
        if (!vehicle.bodyType) invalid('bodyType', 'required');
        else if (!BODY_TYPES.includes(vehicle.bodyType)) invalid('bodyType', 'invalid');
    }
    return valid;
}
