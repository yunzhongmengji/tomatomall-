package com.tomatomall.service.impl;

import com.tomatomall.api.mall.vo.TomatomallIndexConfigGoodsVO;
import com.tomatomall.cache.MultiLevelCacheService;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.dao.IndexConfigMapper;
import com.tomatomall.dao.TomatomallGoodsMapper;
import com.tomatomall.entity.IndexConfig;
import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.service.TomatomallIndexConfigService;
import com.tomatomall.util.BeanUtil;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class TomatomallIndexConfigServiceImpl implements TomatomallIndexConfigService {

    @Autowired
    private IndexConfigMapper indexConfigMapper;

    @Autowired
    private TomatomallGoodsMapper goodsMapper;

    @Autowired
    private MultiLevelCacheService multiLevelCacheService;

    @Override
    public PageResult getConfigsPage(PageQueryUtil pageUtil) {
        List<IndexConfig> indexConfigs = indexConfigMapper.findIndexConfigList(pageUtil);
        int total = indexConfigMapper.getTotalIndexConfigs(pageUtil);
        PageResult pageResult = new PageResult(indexConfigs, total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }

    @Override
    public String saveIndexConfig(IndexConfig indexConfig) {
        if (goodsMapper.selectByPrimaryKey(indexConfig.getGoodsId()) == null) {
            return ServiceResultEnum.GOODS_NOT_EXIST.getResult();
        }
        if (indexConfigMapper.selectByTypeAndGoodsId(indexConfig.getConfigType(), indexConfig.getGoodsId()) != null) {
            return ServiceResultEnum.SAME_INDEX_CONFIG_EXIST.getResult();
        }
        if (indexConfigMapper.insertSelective(indexConfig) > 0) {
            multiLevelCacheService.evictByPrefix(MultiLevelCacheService.INDEX_GOODS_KEY_PREFIX);
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public String updateIndexConfig(IndexConfig indexConfig) {
        if (goodsMapper.selectByPrimaryKey(indexConfig.getGoodsId()) == null) {
            return ServiceResultEnum.GOODS_NOT_EXIST.getResult();
        }
        IndexConfig temp = indexConfigMapper.selectByPrimaryKey(indexConfig.getConfigId());
        if (temp == null) {
            return ServiceResultEnum.DATA_NOT_EXIST.getResult();
        }
        IndexConfig temp2 = indexConfigMapper.selectByTypeAndGoodsId(indexConfig.getConfigType(), indexConfig.getGoodsId());
        if (temp2 != null && !temp2.getConfigId().equals(indexConfig.getConfigId())) {
            //goodsId相同且不同id 不能继续修改
            return ServiceResultEnum.SAME_INDEX_CONFIG_EXIST.getResult();
        }
        indexConfig.setUpdateTime(new Date());
        if (indexConfigMapper.updateByPrimaryKeySelective(indexConfig) > 0) {
            multiLevelCacheService.evictByPrefix(MultiLevelCacheService.INDEX_GOODS_KEY_PREFIX);
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public IndexConfig getIndexConfigById(Long id) {
        return indexConfigMapper.selectByPrimaryKey(id);
    }

    @Override
    public List<TomatomallIndexConfigGoodsVO> getConfigGoodsesForIndex(int configType, int number) {
        String cacheKey = MultiLevelCacheService.INDEX_GOODS_KEY_PREFIX + configType + ":" + number;
        List<TomatomallIndexConfigGoodsVO> result = multiLevelCacheService.getOrLoad(
                cacheKey, () -> loadConfigGoodsesFromDb(configType, number));
        return result == null ? new ArrayList<>() : result;
    }

    private List<TomatomallIndexConfigGoodsVO> loadConfigGoodsesFromDb(int configType, int number) {
        List<TomatomallIndexConfigGoodsVO> tomatomallIndexConfigGoodsVOS = new ArrayList<>(number);
        List<IndexConfig> indexConfigs = indexConfigMapper.findIndexConfigsByTypeAndNum(configType, number);
        if (!CollectionUtils.isEmpty(indexConfigs)) {
            List<Long> goodsIds = indexConfigs.stream().map(IndexConfig::getGoodsId).collect(Collectors.toList());
            List<TomatomallGoods> tomatomallGoods = goodsMapper.selectByPrimaryKeys(goodsIds);
            tomatomallIndexConfigGoodsVOS = BeanUtil.copyList(tomatomallGoods, TomatomallIndexConfigGoodsVO.class);
            for (TomatomallIndexConfigGoodsVO tomatomallIndexConfigGoodsVO : tomatomallIndexConfigGoodsVOS) {
                String goodsName = tomatomallIndexConfigGoodsVO.getGoodsName();
                String goodsIntro = tomatomallIndexConfigGoodsVO.getGoodsIntro();
                if (goodsName != null && goodsName.length() > 30) {
                    goodsName = goodsName.substring(0, 30) + "...";
                    tomatomallIndexConfigGoodsVO.setGoodsName(goodsName);
                }
                if (goodsIntro != null && goodsIntro.length() > 22) {
                    goodsIntro = goodsIntro.substring(0, 22) + "...";
                    tomatomallIndexConfigGoodsVO.setGoodsIntro(goodsIntro);
                }
            }
        }
        return tomatomallIndexConfigGoodsVOS;
    }

    @Override
    public Boolean deleteBatch(Long[] ids) {
        if (ids.length < 1) {
            return false;
        }
        boolean deleted = indexConfigMapper.deleteBatch(ids) > 0;
        if (deleted) {
            multiLevelCacheService.evictByPrefix(MultiLevelCacheService.INDEX_GOODS_KEY_PREFIX);
        }
        return deleted;
    }
}
