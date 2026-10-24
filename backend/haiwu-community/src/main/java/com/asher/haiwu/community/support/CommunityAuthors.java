package com.asher.haiwu.community.support;

import com.asher.haiwu.client.UserClient;
import com.asher.haiwu.client.dto.UserBriefVO;
import com.asher.haiwu.community.vo.CommunityViews.Author;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class CommunityAuthors {
    private final UserClient users;
    private final Cache<Long, UserBriefVO> cache = Caffeine.newBuilder().maximumSize(5000)
        .expireAfterWrite(Duration.ofMinutes(5)).build();

    public void load(Collection<Long> userIds) {
        List<Long> missing = userIds.stream().distinct().filter(id -> cache.getIfPresent(id) == null).toList();
        for (int i = 0; i < missing.size(); i += 50) {
            try {
                var response = users.briefUsers(missing.subList(i, Math.min(i + 50, missing.size())));
                if (response != null && response.getCode() == 0 && response.getData() != null) {
                    response.getData().forEach(user -> cache.put(user.getUserId(), user));
                }
            } catch (RuntimeException unavailable) {
                log.warn("作者摘要暂不可用，保留帖子并使用匿名署名: {}", unavailable.getClass().getSimpleName());
            }
        }
    }

    public Author author(Long id, String tag) {
        var user = cache.getIfPresent(id);
        Long avatar = user == null ? null : user.getAvatarFileId();
        return new Author(id, user == null ? "社区用户" : user.getNickname(), tag,
            avatar == null || avatar == 0 ? null : "/api/v1/user/media/" + avatar);
    }
}
