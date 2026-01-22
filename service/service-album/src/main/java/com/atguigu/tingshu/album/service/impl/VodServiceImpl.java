package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.config.VodConstantProperties;
import com.atguigu.tingshu.album.service.VodService;
import com.atguigu.tingshu.common.util.UploadFileUtil;
import com.atguigu.tingshu.vo.album.TrackMediaInfoVo;
import com.qcloud.vod.VodUploadClient;
import com.qcloud.vod.model.VodUploadRequest;
import com.qcloud.vod.model.VodUploadResponse;
import com.tencentcloudapi.common.AbstractModel;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import com.tencentcloudapi.vod.v20180717.VodClient;
import com.tencentcloudapi.vod.v20180717.models.*;
import lombok.SneakyThrows;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;


@Service
public class VodServiceImpl implements VodService {

    @Autowired
    private VodConstantProperties vodConstantProperties;


    //上传声音
    @SneakyThrows
    @Override
    public Map<String, Object> updateVod(MultipartFile file) {
        // 创建VodUploadClient，传入腾讯云账号id和key
        VodUploadClient client =
                new VodUploadClient(vodConstantProperties.getSecretId(),
                        vodConstantProperties.getSecretKey());
        //创建上传音频request对象
        VodUploadRequest request = new VodUploadRequest();
        //设置上传文件需要信息
        String tempPath = UploadFileUtil.uploadTempPath(vodConstantProperties.getTempPath(), file);
        request.setMediaFilePath(tempPath);

        //设置任务流，比如转码，截图，使用SimpleAesEncryptPreset
        request.setProcedure(vodConstantProperties.getProcedure());

        VodUploadResponse response =
                client.upload(vodConstantProperties.getRegion(), request);

        //  创建map 对象
        Map<String, Object> map = new HashMap<>();
        //上传文件在腾讯云id唯一标识
        map.put("mediaFileId",response.getFileId());
        //音视频文件生成播放地址
        map.put("mediaUrl",response.getMediaUrl());
        //  返回map 数据
        return map;
    }

    @Override
    public TrackMediaInfoVo getTrackMediaInfo(String mediaFileId) {
        try{
            Credential cred = new Credential(vodConstantProperties.getSecretId(),
                    vodConstantProperties.getSecretKey());
            // 实例化一个http选项，可选的，没有特殊需求可以跳过
            HttpProfile httpProfile = new HttpProfile();
            httpProfile.setEndpoint("vod.tencentcloudapi.com");
            // 实例化一个client选项，可选的，没有特殊需求可以跳过
            ClientProfile clientProfile = new ClientProfile();
            clientProfile.setHttpProfile(httpProfile);
            // 实例化要请求产品的client对象,clientProfile是可选的
            VodClient client = new VodClient(cred, "", clientProfile);
            // 实例化一个请求对象,每个接口都会对应一个request对象
            DescribeMediaInfosRequest req = new DescribeMediaInfosRequest();
            String[] fileIds1 = {mediaFileId};
            req.setFileIds(fileIds1);

            // 返回的resp是一个DescribeMediaInfosResponse的实例，与请求对象对应
            DescribeMediaInfosResponse resp = client.DescribeMediaInfos(req);

            // 输出json格式的字符串回包
            System.out.println(AbstractModel.toJsonString(resp));

            if (resp.getMediaInfoSet().length>0){
                //  获取到
                MediaInfo mediaInfo = resp.getMediaInfoSet()[0];
                //  创建流媒体信息对象
                TrackMediaInfoVo trackMediaInfoVo = new TrackMediaInfoVo();
                trackMediaInfoVo.setDuration(mediaInfo.getMetaData().getDuration());
                trackMediaInfoVo.setSize(mediaInfo.getMetaData().getSize());
                trackMediaInfoVo.setMediaUrl(mediaInfo.getBasicInfo().getMediaUrl());
                trackMediaInfoVo.setType(mediaInfo.getBasicInfo().getType());
                //  返回数据
                return trackMediaInfoVo;
            }
        } catch (TencentCloudSDKException e) {
            System.out.println(e.toString());
        }
        return null;
    }

    @SneakyThrows
    @Override
    public void removeTrack(String mediaFileId) {
        Credential cred = new Credential(vodConstantProperties.getSecretId(), vodConstantProperties.getSecretKey());
        // 实例化要请求产品的client对象,clientProfile是可选的
        VodClient client = new VodClient(cred, "");
        // 实例化一个请求对象,每个接口都会对应一个request对象
        DeleteMediaRequest req = new DeleteMediaRequest();
        req.setFileId(mediaFileId);
        // 返回的resp是一个DeleteMediaResponse的实例，与请求对象对应
        DeleteMediaResponse response = client.DeleteMedia(req);
    }
}
