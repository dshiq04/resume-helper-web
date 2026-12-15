package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.jobtrack.application.mapper.ShareReactionMapper;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.system.config.RedisSettings;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 赞/踩批量聚合计数单测：保证 listAll / detail 不再逐条查询数据库。
 */
class ShareReactionStoreTest {

    @BeforeAll
    static void initTableInfo() {
        // 纯单测没有 Spring/MyBatis 启动过程，手动注册实体元数据以支持 LambdaQuery。
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), ShareReaction.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void countByTargetsQueriesDatabaseOnceAndGroupsByTarget() {
        ShareReactionMapper mapper = mock(ShareReactionMapper.class);
        ObjectProvider<RedissonClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        RedisSettings settings = mock(RedisSettings.class);

        when(mapper.selectList(any())).thenReturn(List.of(
                row("link-1", ShareReactionStore.REACTION_LIKE, "user:1"),
                row("link-1", ShareReactionStore.REACTION_LIKE, "user:2"),
                row("link-1", ShareReactionStore.REACTION_DISLIKE, "user:3"),
                row("link-2", ShareReactionStore.REACTION_DISLIKE, "user:4"),
                row("link-1", ShareReactionStore.REACTION_LIKE, "user:1")
        ));

        ShareReactionStore store = new ShareReactionStore(mapper, provider, settings);
        Map<String, long[]> result = store.countByTargets(
                ShareReactionStore.TARGET_LINK, List.of("link-1", "link-2", "link-3"));

        // 只查一次数据库，且空目标也有默认值。
        verify(mapper, times(1)).selectList(any());
        assertThat(result).containsKeys("link-1", "link-2", "link-3");
        assertThat(result.get("link-1")).containsExactly(2L, 1L);
        assertThat(result.get("link-2")).containsExactly(0L, 1L);
        assertThat(result.get("link-3")).containsExactly(0L, 0L);
    }

    private ShareReaction row(String targetId, String reaction, String actorKey) {
        ShareReaction row = new ShareReaction();
        row.setTargetId(targetId);
        row.setReaction(reaction);
        row.setActorKey(actorKey);
        return row;
    }
}
