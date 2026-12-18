package com.jobtrack.application.config;

import com.jobtrack.system.pojo.vo.UserResumeVO;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证结构化简历缓存值可被 Redis 序列化器正常读写，避免不可变集合导致缓存反序列化失败。
 */
class CacheSerializerTest {

    @Test
    void roundTripsResumeListWithMutableCollections() {
        LinkedHashMap<String, Object> content = new LinkedHashMap<>();
        LinkedHashMap<String, Object> basic = new LinkedHashMap<>();
        basic.put("name", "测试");
        content.put("basic", basic);
        content.put("education", new ArrayList<>());

        UserResumeVO resume = new UserResumeVO();
        resume.setId("1");
        resume.setName("默认简历");
        resume.setUserId("8");
        resume.setVisible(true);
        resume.setContent(content);
        List<UserResumeVO> list = new ArrayList<>();
        list.add(resume);

        GenericJackson2JsonRedisSerializer serializer = CacheConfig.redisSerializer();
        byte[] bytes = serializer.serialize(list);
        Object restored = serializer.deserialize(bytes);

        assertThat(restored).isInstanceOf(ArrayList.class);
        List<?> restoredList = (List<?>) restored;
        assertThat(restoredList).hasSize(1);
        assertThat(restoredList.get(0)).isInstanceOf(UserResumeVO.class);
        UserResumeVO restoredResume = (UserResumeVO) restoredList.get(0);
        assertThat(restoredResume.getName()).isEqualTo("默认简历");
        assertThat(restoredResume.getVisible()).isTrue();
        assertThat(restoredResume.getContent()).isInstanceOf(LinkedHashMap.class);
    }
}
