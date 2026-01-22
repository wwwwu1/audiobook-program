package com.atguigu.tingshu.user.strategy;

import com.atguigu.tingshu.common.execption.GuiguException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * @author admin
 */
@Component
public class StrategyFactory {
    /**
     * 将IOC容器中ItemTypeStrategy接口下所有实现类对象注入到Map中
     * Map中Key：Bean对象ID
     * Map中Value：实现类对象
     * {"1001":购买类型为专辑策略类对象}
     * {"1002":购买类型为声音策略类对象}
     * {"1003":购买类型为会员策略类对象}
     */
    @Autowired
    private Map<String, ItemTypeStrategy> itemTypeStrategy;

    //根据不同类型返回不同对象
    public ItemTypeStrategy getItemTypeStrategy(String itemType){
        boolean flag = itemTypeStrategy.containsKey(itemType);
        if (flag) {
            return itemTypeStrategy.get(itemType);
        }
        throw new GuiguException(500, "该策略" + itemType + "实现类不存在");
    }
}
