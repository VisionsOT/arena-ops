package com.arenaops.mapper;

import com.arenaops.entity.Notification;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface NotificationMapper {

    int insert(Notification notification);

    List<Notification> page(@Param("userId") Long userId, @Param("isRead") Integer isRead);

    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    int markAllRead(@Param("userId") Long userId);

    int countUnread(@Param("userId") Long userId);
}
