import { useEffect, useState, type ComponentType } from 'react';
import { Link, type LinkProps } from 'react-router';
import { useLanguage } from '../i18n';
import { Icon } from './ui';

export function PublicId({
    value,
    href,
    linkComponent: ValueLink = Link,
}: {
    value?: string | null;
    href?: string;
    linkComponent?: ComponentType<LinkProps>;
}) {
    const { t } = useLanguage();
    const [state, setState] = useState<'idle' | 'copied' | 'failed'>('idle');
    useEffect(() => {
        setState('idle');
    }, [value]);
    useEffect(() => {
        if (state === 'idle') return;
        const timer = window.setTimeout(() => setState('idle'), 3000);
        return () => window.clearTimeout(timer);
    }, [state]);
    if (!value) return null;
    const text = `#${value}`;

    async function copy() {
        try {
            if (navigator.clipboard && window.isSecureContext) {
                await navigator.clipboard.writeText(text);
            } else {
                const previous = document.activeElement;
                const input = document.createElement('textarea');
                input.value = text;
                input.style.position = 'fixed';
                input.style.opacity = '0';
                input.style.fontSize = '16px';
                document.body.appendChild(input);
                input.select();
                let copied: boolean;
                try {
                    copied = document.execCommand('copy');
                } finally {
                    input.remove();
                    if (previous instanceof HTMLElement) previous.focus({ preventScroll: true });
                }
                if (!copied) throw new Error('Copy failed');
            }
            setState('copied');
        } catch {
            setState('failed');
        }
    }

    return (
        <div className="public-id">
            {href ? (
                <ValueLink to={href} className="public-id__value">
                    {text}
                </ValueLink>
            ) : (
                <span className="public-id__value">{text}</span>
            )}
            <button
                type="button"
                className={`public-id__copy${state === 'copied' ? ' is-copied' : ''}`}
                onClick={() => void copy()}
                aria-label={`${t('publicId.copy')} ${text}`}
                title={t(state === 'copied' ? 'publicId.copied' : 'publicId.copy')}
            >
                <Icon name={state === 'copied' ? 'check' : 'copy'} size={16} />
            </button>
            <span className={state === 'failed' ? 'public-id__error' : 'sg-visually-hidden'} role="status">
                {state === 'failed' ? t('publicId.failed') : state === 'copied' ? t('publicId.copied') : ''}
            </span>
        </div>
    );
}
