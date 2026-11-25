import type { ComponentPropsWithoutRef } from 'react';
import { Link, type LinkProps } from 'react-router';
import { useLanguage } from '../i18n';
import { Icon } from './ui';

interface BackCaptionProps {
    label?: string;
    desktopArrowSize?: number;
}

function BackCaption({ label, desktopArrowSize }: BackCaptionProps) {
    const { t } = useLanguage();
    return (
        <>
            <span className={desktopArrowSize ? 'sg-back__arrow is-visible-on-desktop' : 'sg-back__arrow'}>
                <Icon name="arrow-left" size={desktopArrowSize ?? 20} />
            </span>
            <span className="sg-back__label">{label ?? t('common.back')}</span>
        </>
    );
}

export function BackLink({
    className = '',
    label,
    desktopArrowSize,
    ...props
}: Omit<LinkProps, 'children'> & BackCaptionProps) {
    return (
        <Link className={['sg-back', className].filter(Boolean).join(' ')} {...props}>
            <BackCaption label={label} desktopArrowSize={desktopArrowSize} />
        </Link>
    );
}

export function BackButton({
    className = '',
    label,
    desktopArrowSize,
    ...props
}: Omit<ComponentPropsWithoutRef<'button'>, 'children'> & BackCaptionProps) {
    return (
        <button type="button" className={['sg-back', className].filter(Boolean).join(' ')} {...props}>
            <BackCaption label={label} desktopArrowSize={desktopArrowSize} />
        </button>
    );
}
