import { useEffect, useId, useRef, useState } from 'react';
import { useLanguage } from '../i18n';
import { Icon } from './ui';

export function PhotoPicker({
    limit = 6,
    onChange,
    disabled = false,
}: {
    limit?: number;
    onChange?: (files: File[]) => void;
    disabled?: boolean;
}) {
    const id = useId();
    const { t } = useLanguage();
    const [files, setFiles] = useState<{ file: File; url: string }[]>([]);
    const [errors, setErrors] = useState<string[]>([]);
    const urls = useRef(new Set<string>());
    useEffect(
        () => () => {
            for (const url of urls.current) URL.revokeObjectURL(url);
            urls.current.clear();
        },
        [],
    );
    return (
        <div className="photo-picker">
            <label className="sg-inline-action" htmlFor={id}>
                <Icon name="plus" size={18} />
                {t('future.photos.label')}
            </label>
            <input
                className="photo-picker__input"
                id={id}
                type="file"
                disabled={disabled}
                accept="image/jpeg,image/png,image/webp"
                multiple={limit > 1}
                aria-describedby={`${id}-hint`}
                onChange={(event) => {
                    const next = [...files],
                        problems = new Set<string>();
                    for (const file of event.target.files || []) {
                        if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
                            problems.add('typeError');
                            continue;
                        }
                        if (!file.size || file.size > 5 * 1024 * 1024) {
                            problems.add('sizeError');
                            continue;
                        }
                        if (
                            next.some(
                                (entry) =>
                                    entry.file.name === file.name &&
                                    entry.file.size === file.size &&
                                    entry.file.lastModified === file.lastModified,
                            )
                        )
                            continue;
                        if (next.length >= limit) {
                            problems.add('countError');
                            continue;
                        }
                        const url = URL.createObjectURL(file);
                        urls.current.add(url);
                        next.push({ file, url });
                    }
                    setFiles(next);
                    onChange?.(next.map((entry) => entry.file));
                    setErrors([...problems]);
                    event.target.value = '';
                }}
            />
            <p className="account-form__help" id={`${id}-hint`}>
                {t('future.photos.hint', { count: limit })}
            </p>
            {errors.length > 0 && (
                <p role="alert" className="photo-picker__error">
                    {errors.map((error) => t(`future.photos.${error}`, { count: limit })).join(' ')}
                </p>
            )}
            <div className="photo-picker__list">
                {files.map((entry) => (
                    <figure className="photo-picker__item" key={entry.url}>
                        <img className="photo-picker__image" src={entry.url} alt={entry.file.name} />
                        <button
                            type="button"
                            disabled={disabled}
                            className="photo-picker__remove"
                            aria-label={t('future.photos.remove', { name: entry.file.name })}
                            onClick={() => {
                                URL.revokeObjectURL(entry.url);
                                urls.current.delete(entry.url);
                                const next = files.filter((file) => file !== entry);
                                setFiles(next);
                                onChange?.(next.map((value) => value.file));
                            }}
                        >
                            <Icon name="close" size={18} />
                        </button>
                    </figure>
                ))}
            </div>
        </div>
    );
}
