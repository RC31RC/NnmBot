package com.nnm.bot.warframe.persistent.curated.service.reference;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityApplyDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityPendingPreviewDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityPreviewDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityPreviewPageDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeCommunityQuery;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityApplyVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityDatasetVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityRecordVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityRivenAttributeVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityArbitrationGradeVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityArbitrationNodeVO;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface WarframeCommunityDataService {
    /**
     * 列出官方星图中可用于仲裁社区资料的节点。
     *
     * @return 已采纳官方节点的键、显示名称与星系名称。
     */
    List<WarframeCommunityArbitrationNodeVO> arbitrationNodes();

    /**
     * 列出当前认可的仲裁效率评级。
     *
     * @return 按评级顺序排列的评级选项。
     */
    List<WarframeCommunityArbitrationGradeVO> arbitrationEfficiencyGrades();

    /**
     * 列出已采纳的官方可用裂罅属性，供别名或组合选择。
     *
     * @return 属性编码与展示名称；未导入官方定义时为空。
     */
    List<WarframeCommunityRivenAttributeVO> rivenAttributes();

    /**
     * 列出当前支持的数据文件。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeCommunityDatasetVO> datasets();

    /**
     * 按查询条件筛选社区人工资料并返回分页结果。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param warframeCommunityQuery 当前业务的查询条件。
     * @return 包含当前页记录及总数的分页结果。
     */
    PageResult<WarframeCommunityRecordVO<?>> query(String dataset, WarframeCommunityQuery warframeCommunityQuery);

    /**
     * 生成变更预览，供后续确认采纳。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param json 待绑定的 JSON 文本。
     * @return 游戏资料社区预览对象。
     */
    WarframeCommunityPreviewDTO preview(String dataset, String json);

    /**
     * 列出尚未过期、未丢弃或采纳的社区预览。
     *
     * @return 全部社区资料类型的待审核索引。
     */
    List<WarframeCommunityPendingPreviewDTO> pendingPreviews();

    /**
     * 读取上传文件并生成人工资料的变更预览。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param file 本次上传或读取的文件。
     * @return 游戏资料社区预览对象。
     */
    WarframeCommunityPreviewDTO uploadPreview(String dataset, MultipartFile file);

    /**
     * 读取已冻结预览中的一页变更。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param id 目标记录的本地主键或协议标识。
     * @param page 从一开始的页码。
     * @param size 当前操作允许的数据数量。
     * @return 游戏资料社区预览分页对象。
     */
    WarframeCommunityPreviewPageDTO previewPage(String dataset, String id, int page, int size);

    /**
     * 返回当前冻结预览中全部可选操作的 ID，供跨页全选使用。
     *
     * @param dataset 社区数据集代码。
     * @param id 冻结预览 ID。
     * @return 全部操作 ID。
     */
    List<String> operationIds(String dataset, String id);

    /**
     * 丢弃指定的有效社区预览，不改变已采纳的业务记录。
     *
     * @param dataset 社区数据集代码。
     * @param id 待丢弃预览 ID。
     */
    void discard(String dataset, String id);

    /**
     * 采纳已经确认的业务变更。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param warframeCommunityApplyDTO 本次新增、修改或执行操作使用的已接收参数。
     * @return 本次社区资料采纳结果及变更数量。
     */
    WarframeCommunityApplyVO apply(String dataset, WarframeCommunityApplyDTO warframeCommunityApplyDTO);

    /**
     * 校验权限后删除社区人工资料，并维护关联资源。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param id 目标记录的本地主键。
     */
    void delete(String dataset, long id);

}
