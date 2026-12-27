package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotFencingItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 道具编号稳定，已下架道具仍供管理端维护。 */
public interface BotFencingItemRepository extends JpaRepository<BotFencingItem, Long> {
    /** 返回在售道具。 */
    List<BotFencingItem> findByEnabledTrueOrderById();
}
