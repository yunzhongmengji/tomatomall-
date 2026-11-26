package com.tomatomall.dao;

import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.entity.StockNumDTO;
import com.tomatomall.util.PageQueryUtil;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TomatomallGoodsMapper {
    int deleteByPrimaryKey(Long goodsId);

    int insert(TomatomallGoods record);

    int insertSelective(TomatomallGoods record);

    TomatomallGoods selectByPrimaryKey(Long goodsId);

    TomatomallGoods selectByCategoryIdAndName(@Param("goodsName") String goodsName, @Param("goodsCategoryId") Long goodsCategoryId);

    int updateByPrimaryKeySelective(TomatomallGoods record);

    int updateByPrimaryKeyWithBLOBs(TomatomallGoods record);

    int updateByPrimaryKey(TomatomallGoods record);

    List<TomatomallGoods> findTomatomallGoodsList(PageQueryUtil pageUtil);

    int getTotalTomatomallGoods(PageQueryUtil pageUtil);

    List<TomatomallGoods> selectByPrimaryKeys(List<Long> goodsIds);

    List<TomatomallGoods> findTomatomallGoodsListBySearch(PageQueryUtil pageUtil);

    int getTotalTomatomallGoodsBySearch(PageQueryUtil pageUtil);

    int batchInsert(@Param("tomatomallGoodsList") List<TomatomallGoods> tomatomallGoodsList);

    int updateStockNum(@Param("stockNumDTOS") List<StockNumDTO> stockNumDTOS);

    int deductStockWithOptimisticLock(@Param("goodsId") Long goodsId, @Param("count") Integer count);

    int recoverStockNum(@Param("stockNumDTOS") List<StockNumDTO> stockNumDTOS);

    int batchUpdateSellStatus(@Param("orderIds")Long[] orderIds,@Param("sellStatus") int sellStatus);

}