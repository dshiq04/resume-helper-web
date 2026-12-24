package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.NotificationDTO;
import com.jobtrack.application.pojo.vo.AdminNotificationVO;
import com.jobtrack.application.pojo.vo.NotificationReadersVO;
import com.jobtrack.application.pojo.vo.NotificationRecipientVO;
import com.jobtrack.application.pojo.vo.NotificationSenderVO;
import com.jobtrack.application.pojo.vo.UserNotificationDetailVO;
import com.jobtrack.application.pojo.vo.UserNotificationVO;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.system.security.AuthPrincipal;

import java.util.List;

/**
 * 站内通知：管理端发布 / 修改 / 删除 / 统计阅读情况，普通用户查看并上报读取记录。
 */
public interface NotificationService {

    PageResult<AdminNotificationVO> page(int page, int pageSize, String search);

    AdminNotificationVO get(String id);

    AdminNotificationVO create(NotificationDTO request, AuthPrincipal operator);

    AdminNotificationVO update(String id, NotificationDTO request, AuthPrincipal operator);

    AdminNotificationVO setEnabled(String id, boolean enabled);

    void delete(String id);

    NotificationReadersVO readers(String id);

    /** 可选择的发送方列表（未注销且已启用的用户，支持按用户名 / 昵称搜索）。 */
    List<NotificationSenderVO> senders(String search);

    /** 可选择的指定接收人列表（当前有效普通用户，支持按用户名 / 昵称搜索）。 */
    List<NotificationRecipientVO> recipients(String search);

    List<UserNotificationVO> listForUser(AuthPrincipal principal);

    /** 用户端通知分页查询：标题按 ngram 分词搜索，状态支持 READ / UNREAD。 */
    PageResult<UserNotificationVO> pageForUser(
            AuthPrincipal principal, int page, int pageSize, String search, String status);

    /** 用户端未读通知数量。 */
    long unreadCountForUser(AuthPrincipal principal);

    UserNotificationDetailVO detailForUser(String id, AuthPrincipal principal);

    UserNotificationDetailVO markRead(String id, AuthPrincipal principal);

    /** RabbitMQ 延迟队列 + 死信交换机到期后把定时通知标记为已发布。 */
    void activateScheduled(String notificationId, String token);

    /** 应用启动时恢复未发布的定时通知：已到期的直接发布，未到期的重新投递延迟消息。 */
    void recoverScheduled();
}
