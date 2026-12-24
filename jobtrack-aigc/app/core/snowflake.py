"""与 Java MyBatis-Plus IdWorker 风格一致的字符串雪花 ID 生成器。"""

from __future__ import annotations

import threading
import time

_EPOCH = 1288834974657
_WORKER_ID_BITS = 5
_DATACENTER_ID_BITS = 5
_SEQUENCE_BITS = 12
_MAX_SEQUENCE = (1 << _SEQUENCE_BITS) - 1


class SnowflakeGenerator:
    def __init__(self, worker_id: int = 1, datacenter_id: int = 1) -> None:
        self.worker_id = worker_id & ((1 << _WORKER_ID_BITS) - 1)
        self.datacenter_id = datacenter_id & ((1 << _DATACENTER_ID_BITS) - 1)
        self.sequence = 0
        self.last_timestamp = -1
        self._lock = threading.Lock()

    def next_id(self) -> str:
        with self._lock:
            timestamp = int(time.time() * 1000)
            if timestamp < self.last_timestamp:
                timestamp = self.last_timestamp
            if timestamp == self.last_timestamp:
                self.sequence = (self.sequence + 1) & _MAX_SEQUENCE
                if self.sequence == 0:
                    while timestamp <= self.last_timestamp:
                        timestamp = int(time.time() * 1000)
            else:
                self.sequence = 0
            self.last_timestamp = timestamp
            value = (
                ((timestamp - _EPOCH) << (10 + _SEQUENCE_BITS))
                | (self.datacenter_id << (_SEQUENCE_BITS + _WORKER_ID_BITS))
                | (self.worker_id << _SEQUENCE_BITS)
                | self.sequence
            )
            return str(value)


_generator = SnowflakeGenerator()


def next_id() -> str:
    return _generator.next_id()
