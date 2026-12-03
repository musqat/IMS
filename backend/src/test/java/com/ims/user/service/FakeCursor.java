package com.ims.user.service;

import org.springframework.data.redis.core.Cursor;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/** 주어진 키를 차례로 내주는 SCAN 커서 흉내 */
final class FakeCursor {

    private FakeCursor() {
    }

    @SuppressWarnings("unchecked")
    static Cursor<String> of(Collection<String> keys) {
        Iterator<String> iterator = List.copyOf(keys).iterator();
        Cursor<String> cursor = mock(Cursor.class);
        given(cursor.hasNext()).willAnswer(i -> iterator.hasNext());
        given(cursor.next()).willAnswer(i -> iterator.next());
        return cursor;
    }
}
