import { useEffect, useRef } from 'react';
import { useLocation, useSearchParams } from 'react-router';
import { listPage } from './publicationReturn';

interface InfiniteList {
    data: { pages: unknown[] } | undefined;
    hasNextPage: boolean;
    isFetching: boolean;
    isError: boolean;
    fetchNextPage: () => Promise<{ data?: { pages: unknown[] }; isError: boolean }>;
}

// Infinite lists retain their loaded depth in the URL, so returning after a full
// reload works even when the query cache is empty. Stop at the last available page.
export function useListDepth(results: InfiniteList) {
    const [params, setParams] = useSearchParams();
    const location = useLocation();
    const active = useRef<string | null>(location.key);
    useEffect(() => {
        active.current = location.key;
        return () => {
            active.current = null;
        };
    }, [location.key]);
    const depth = Math.max(1, listPage(params.get('pages')));
    const loaded = results.data?.pages.length ?? 0;
    const { hasNextPage, isFetching, isError, fetchNextPage } = results;
    useEffect(() => {
        if (loaded && loaded < depth && hasNextPage && !isFetching && !isError) void fetchNextPage();
    }, [loaded, depth, hasNextPage, isFetching, isError, fetchNextPage]);

    return async () => {
        const key = location.key;
        const next = await fetchNextPage();
        if (next.isError || !next.data || active.current !== key) return;
        setParams(
            (current) => {
                const updated = new URLSearchParams(current);
                updated.set('pages', String(next.data!.pages.length));
                return updated;
            },
            { replace: true, state: location.state },
        );
    };
}
