package com.halo.player.core.database.dao;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import com.halo.player.core.database.entity.PlaybackStateEntity;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class PlaybackStateDao_Impl implements PlaybackStateDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<PlaybackStateEntity> __insertionAdapterOfPlaybackStateEntity;

  public PlaybackStateDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfPlaybackStateEntity = new EntityInsertionAdapter<PlaybackStateEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `saved_playback_state` (`id`,`lastTrackId`,`lastPositionMs`,`lastSpeed`,`repeatMode`,`isShuffle`,`updatedAt`) VALUES (?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final PlaybackStateEntity entity) {
        statement.bindLong(1, entity.getId());
        if (entity.getLastTrackId() == null) {
          statement.bindNull(2);
        } else {
          statement.bindString(2, entity.getLastTrackId());
        }
        statement.bindLong(3, entity.getLastPositionMs());
        statement.bindDouble(4, entity.getLastSpeed());
        statement.bindString(5, entity.getRepeatMode());
        final int _tmp = entity.isShuffle() ? 1 : 0;
        statement.bindLong(6, _tmp);
        statement.bindLong(7, entity.getUpdatedAt());
      }
    };
  }

  @Override
  public Object saveState(final PlaybackStateEntity state,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfPlaybackStateEntity.insert(state);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object getSavedState(final Continuation<? super PlaybackStateEntity> $completion) {
    final String _sql = "SELECT * FROM saved_playback_state WHERE id = 1 LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<PlaybackStateEntity>() {
      @Override
      @Nullable
      public PlaybackStateEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfLastTrackId = CursorUtil.getColumnIndexOrThrow(_cursor, "lastTrackId");
          final int _cursorIndexOfLastPositionMs = CursorUtil.getColumnIndexOrThrow(_cursor, "lastPositionMs");
          final int _cursorIndexOfLastSpeed = CursorUtil.getColumnIndexOrThrow(_cursor, "lastSpeed");
          final int _cursorIndexOfRepeatMode = CursorUtil.getColumnIndexOrThrow(_cursor, "repeatMode");
          final int _cursorIndexOfIsShuffle = CursorUtil.getColumnIndexOrThrow(_cursor, "isShuffle");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final PlaybackStateEntity _result;
          if (_cursor.moveToFirst()) {
            final int _tmpId;
            _tmpId = _cursor.getInt(_cursorIndexOfId);
            final String _tmpLastTrackId;
            if (_cursor.isNull(_cursorIndexOfLastTrackId)) {
              _tmpLastTrackId = null;
            } else {
              _tmpLastTrackId = _cursor.getString(_cursorIndexOfLastTrackId);
            }
            final long _tmpLastPositionMs;
            _tmpLastPositionMs = _cursor.getLong(_cursorIndexOfLastPositionMs);
            final float _tmpLastSpeed;
            _tmpLastSpeed = _cursor.getFloat(_cursorIndexOfLastSpeed);
            final String _tmpRepeatMode;
            _tmpRepeatMode = _cursor.getString(_cursorIndexOfRepeatMode);
            final boolean _tmpIsShuffle;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsShuffle);
            _tmpIsShuffle = _tmp != 0;
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _result = new PlaybackStateEntity(_tmpId,_tmpLastTrackId,_tmpLastPositionMs,_tmpLastSpeed,_tmpRepeatMode,_tmpIsShuffle,_tmpUpdatedAt);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
