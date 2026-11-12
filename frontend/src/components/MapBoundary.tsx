import { Component, type ReactNode } from 'react';
import { useLanguage } from '../i18n';
import { Icon } from './ui';

function MapFailure({ retry }: { retry: () => void }) {
    const { t } = useLanguage();
    return (
        <div className="map-empty" role="alert">
            <Icon name="warning" size={22} />
            <p>{t('mapWidget.map_load_failed')}</p>
            <button type="button" className="sg-btn sg-btn--outline sg-btn--sm" onClick={retry}>
                {t('states.retry')}
            </button>
        </div>
    );
}
export class MapBoundary extends Component<{ children: ReactNode }, { failed: boolean; attempt: number }> {
    state = { failed: false, attempt: 0 };
    static getDerivedStateFromError() {
        return { failed: true };
    }
    componentDidCatch(error: Error) {
        console.error('Map render failed', error);
    }
    render() {
        return this.state.failed ? (
            <MapFailure
                retry={() => this.setState((state) => ({ failed: false, attempt: state.attempt + 1 }))}
            />
        ) : (
            <div key={this.state.attempt}>{this.props.children}</div>
        );
    }
}
