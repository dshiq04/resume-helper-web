package com.jobtrack.system.messaging;

/**
 * 「待定事项转正式投递」RPC 消费结果：受影响条数、新建投递记录编号
 * 与对应状态记录（application_changes）编号。
 *
 * <p>待处理事项新增后需要把新建投递编号与投递记录编号回写到 pending_events，
 * 后续修改 / 删除事项时才能直接修改 / 删除对应的状态记录。</p>
 */
public record ApplicationRecordSyncResult(int affected, String applicationId,
                                          String applicationChangeId) {
}
