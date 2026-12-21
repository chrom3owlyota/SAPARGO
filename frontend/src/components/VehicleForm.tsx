import { useRef, useState, type FormEvent } from 'react';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import type { Vehicle } from '../types';
import { Photos } from './Photos';
import { Field, FormError } from './ui';
import { PhoneField, usePhone } from './PhoneField';
import {
    formatPlate,
    formatPlateInput,
    normalizePlate,
    plateError,
    useLicensePlateRules,
} from './licensePlate';
import { ColorSelect, isVehicleColor } from './ColorSelect';
import { cargoVehicle, useCatalogOptions } from './Catalog';

const bodyTypes = ['OPEN', 'CLOSED', 'TENT', 'REFRIGERATED', 'OTHER'];
export function VehicleForm({ onClose, onAdded }: { onClose: () => void; onAdded: () => void }) {
    const { account, setAccount } = useSession();
    const { t } = useLanguage();
    const phone = usePhone();
    const plateRules = useLicensePlateRules();
    const vehicle = account?.vehicle;
    const [values, setValues] = useState({
        type: vehicle?.type || '',
        brand: vehicle?.brand || '',
        model: vehicle?.model || '',
        color: vehicle && isVehicleColor(vehicle.color) ? vehicle.color : '',
        licensePlate: formatPlate(vehicle?.licensePlate),
        passengerCapacity: String(vehicle?.passengerCapacity ?? ''),
        loadCapacityKg: String(vehicle?.loadCapacityKg ?? ''),
        bodyType: vehicle?.bodyType || '',
    });
    const legacyColor = vehicle?.color && !isVehicleColor(vehicle.color) ? vehicle.color : '';
    const [supportsAnimalTransport, setSupportsAnimalTransport] = useState(
        vehicle?.supportsAnimalTransport || false,
    );
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const vehicleTypes = useCatalogOptions('VEHICLE_TYPE', undefined, vehicle?.type).options;
    const cargo = cargoVehicle(values.type);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !account) return;
        const invalid: Record<string, string> = {};
        for (const name of ['type', 'brand', 'model', 'passengerCapacity'] as const) {
            if (!values[name].trim()) invalid[name] = 'required';
            else if (values[name].trim().length > 100) invalid[name] = 'too_long';
        }
        const plate = normalizePlate(values.licensePlate);
        const plateProblem =
            vehicle && plate === vehicle.licensePlate
                ? null
                : plateError(values.licensePlate, plateRules.data);
        if (plateProblem) invalid.licensePlate = plateProblem;
        if (!isVehicleColor(values.color)) invalid.color = 'required';
        if (
            values.passengerCapacity &&
            (!/^\d+$/.test(values.passengerCapacity) || Number(values.passengerCapacity) > 60)
        )
            invalid.passengerCapacity = 'out_of_range';
        if (cargo) {
            if (
                !/^(?:0|[1-9]\d{0,8})(?:\.\d{1,3})?$/.test(values.loadCapacityKg) ||
                Number(values.loadCapacityKg) < 0.001
            )
                invalid.loadCapacityKg = 'vehicle_load_capacity';
            if (!bodyTypes.includes(values.bodyType)) invalid.bodyType = 'required';
        }
        const phoneValid = phone.validate();
        setErrors(invalid);
        setError(undefined);
        if (Object.keys(invalid).length || !phoneValid) return;
        lock.current = true;
        setBusy(true);
        try {
            await phone.save();
            const updated = await request<Vehicle>('/api/account/vehicle', {
                method: vehicle ? 'PUT' : 'POST',
                body: {
                    ...values,
                    supportsAnimalTransport,
                    brand: values.brand.trim(),
                    model: values.model.trim(),
                    color: values.color,
                    licensePlate: plate,
                    passengerCapacity: Number(values.passengerCapacity),
                    loadCapacityKg: cargo ? values.loadCapacityKg : null,
                    bodyType: cargo ? values.bodyType : null,
                },
            });
            const current = await request<typeof account>('/api/account');
            setAccount({ ...current, vehicle: updated });
            if (!vehicle) onAdded();
            else onClose();
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <form className="sg-form" id="vehicle-form" noValidate onSubmit={submit}>
            <p className="sg-hint">{t(vehicle ? 'profile.editVehicleHint' : 'profileUi.addVehicleHint')}</p>
            <FormError error={error} />
            <PhoneField phone={phone} />
            <div className="sg-form-grid sg-form-grid--2">
                {(Object.keys(values) as (keyof typeof values)[])
                    .filter((name) => cargo || !['loadCapacityKg', 'bodyType'].includes(name))
                    .map((name) => (
                        <Field
                            key={name}
                            id={`vehicle-${name}`}
                            name={name}
                            label={`vehicle.fields.${name}`}
                            error={errors[name]}
                            className={name === 'type' ? 'sg-field--wide' : ''}
                            hint={name === 'licensePlate' ? 'vehicle.licensePlateHint' : undefined}
                        >
                            {name === 'color' ? (
                                <>
                                    <ColorSelect
                                        id="vehicle-color"
                                        value={values.color}
                                        invalid={!!errors.color}
                                        onChange={(color) => setValues({ ...values, color })}
                                    />
                                    {legacyColor && (
                                        <p className="sg-hint">
                                            {t('vehicle.colorLegacy', { color: legacyColor })}
                                        </p>
                                    )}
                                </>
                            ) : name === 'type' || name === 'bodyType' ? (
                                <select
                                    className="sg-select"
                                    id={`vehicle-${name}`}
                                    value={values[name]}
                                    onChange={(event) => setValues({ ...values, [name]: event.target.value })}
                                >
                                    <option value="">
                                        {t(name === 'type' ? 'vehicle.chooseType' : 'vehicle.chooseBody')}
                                    </option>
                                    {(name === 'type'
                                        ? vehicleTypes
                                        : bodyTypes.map((value) => ({ value, label: t(`bodyType.${value}`) }))
                                    ).map((option) => (
                                        <option key={option.value} value={option.value}>
                                            {option.label}
                                        </option>
                                    ))}
                                </select>
                            ) : (
                                <input
                                    className="sg-input"
                                    id={`vehicle-${name}`}
                                    name={name}
                                    type={
                                        ['passengerCapacity', 'loadCapacityKg'].includes(name)
                                            ? 'number'
                                            : 'text'
                                    }
                                    step={name === 'loadCapacityKg' ? '.001' : '1'}
                                    min="0"
                                    value={values[name]}
                                    aria-invalid={!!errors[name]}
                                    aria-describedby={
                                        name === 'licensePlate'
                                            ? `vehicle-licensePlate-hint${errors[name] ? ' vehicle-licensePlate-error' : ''}`
                                            : undefined
                                    }
                                    placeholder={t(`vehicle.placeholders.${name}`)}
                                    {...(name === 'licensePlate' && {
                                        autoCapitalize: 'characters',
                                        autoComplete: 'off',
                                        spellCheck: false,
                                        maxLength: 16,
                                    })}
                                    onChange={(event) =>
                                        setValues({
                                            ...values,
                                            [name]:
                                                name === 'licensePlate'
                                                    ? formatPlateInput(event.target.value)
                                                    : event.target.value,
                                        })
                                    }
                                />
                            )}
                        </Field>
                    ))}
            </div>
            <label className="sg-check">
                <input
                    type="checkbox"
                    checked={supportsAnimalTransport}
                    onChange={(event) => setSupportsAnimalTransport(event.target.checked)}
                />
                <span>{t('vehicle.supportsAnimals')}</span>
            </label>
            {vehicle && (
                <details className="profile-photo-preview">
                    <summary className="sg-inline-action">{t('profileUi.vehiclePhotos')}</summary>
                    <Photos ownerType="VEHICLE" ownerId={vehicle.id} editable />
                </details>
            )}
            <div className="profile-form__actions">
                <button type="button" className="sg-btn sg-btn--ghost" disabled={busy} onClick={onClose}>
                    {t('common.cancel')}
                </button>
                <button type="submit" className="sg-btn sg-btn--primary" disabled={busy}>
                    {t('vehicle.save')}
                </button>
            </div>
        </form>
    );
}
