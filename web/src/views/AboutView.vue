<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()
const updatedAt = '2026-12-23'
</script>

<template>
  <div class="page about">
    <div class="doc-top">
      <button class="back" @click="router.back()">‹</button>
      <span>隐私与条款</span>
    </div>

    <div class="doc-hero">
      <div class="doc-hero-title">隐私政策与免责声明</div>
      <div class="doc-hero-sub">最后更新：{{ updatedAt }}</div>
    </div>

    <!-- 隐私政策 -->
    <section class="card">
      <div class="doc-h">隐私政策</div>
      <p class="doc-p">
        FitLife（以下简称「本应用」）重视你的个人信息保护。本政策说明我们收集哪些信息、如何使用与保护这些信息，以及你享有的权利。使用本应用即表示你已阅读并同意本政策。
      </p>

      <div class="doc-h2">一、我们收集的信息</div>
      <div class="doc-li">1. 账号与登录标识：网页版使用你的手机号作为登录标识，仅用于接收登录验证码并识别账号；小程序端使用微信 openid 匿名标识。手机号不会对外展示，也不用于营销。</div>
      <div class="doc-li">2. 身体档案：你主动填写的昵称、性别、出生年份、身高、体重、活动量、目标类型与目标体重，用于计算每日热量与营养素目标。</div>
      <div class="doc-li">3. 记录数据：你添加的饮食记录（食物、份量、餐次）与体重记录。</div>
      <div class="doc-li">4. 对话内容：你与智能助手的对话文本，用于理解记录意图并生成回复。</div>
      <div class="doc-li">5. 图片：仅当你主动使用「拍照识别」时，图片会临时发送给视觉模型用于识别食物，识别完成后不保存原图。</div>

      <div class="doc-h2">二、信息的使用目的</div>
      <div class="doc-li">· 计算并展示你的每日热量与营养素目标、摄入进度与趋势</div>
      <div class="doc-li">· 解析你的自然语言描述，生成对应的饮食记录</div>
      <div class="doc-li">· 在应用内提供多轮对话上下文，使助手能联系前文回答</div>
      <div class="doc-li">· 我们不将上述信息用于广告投放、用户画像或任何营销用途</div>

      <div class="doc-h2">三、信息的存储与保护</div>
      <div class="doc-li">· 数据存储于位于中华人民共和国境内的服务器数据库中</div>
      <div class="doc-li">· 助手对话上下文仅临时缓存在内存数据库中，最长保留 30 分钟，超时自动清除</div>
      <div class="doc-li">· 我们采用访问令牌鉴权，不同用户之间的数据彼此隔离，无法互相访问</div>
      <div class="doc-li">· 我们不主动向任何第三方出售、出租你的个人信息</div>

      <div class="doc-h2">四、第三方服务</div>
      <p class="doc-p">
        为实现智能对话功能，你的对话文本会通过加密通道传输至第三方大语言模型服务（DeepSeek）进行处理，以生成回复内容。该传输仅包含对话文本，不包含你的身份标识。若启用真实短信发送，你的手机号会提供给阿里云短信服务，仅用于发送登录验证码。使用「拍照识别」时，图片会传输至阿里云百炼视觉模型（Qwen-VL）用于识别食物名称与分量，不包含你的身份标识，原图不会被保存。除上述情形外，我们不会向第三方共享你的个人信息。
      </p>

      <div class="doc-h2">五、你的权利</div>
      <div class="doc-li">· 你可以随时在「我的」页面查看和修改你的身体档案</div>
      <div class="doc-li">· 你可以删除任意一条饮食或体重记录</div>
      <div class="doc-li">· 你可以通过「清空助手对话记忆」立即清除对话上下文</div>
      <div class="doc-li">· 如需删除全部数据或注销账号，可通过应用内反馈方式提出，我们将在 15 个工作日内处理</div>

      <div class="doc-h2">六、未成年人保护</div>
      <p class="doc-p">本应用面向成年人使用。若你未满 14 周岁，请在监护人陪同下阅读本政策，并在取得监护人同意后使用。</p>

      <div class="doc-h2">七、政策更新</div>
      <p class="doc-p">本政策可能因功能调整而更新，更新后将在本页面公布并标注最新日期。若涉及重大变更，我们会在应用内显著位置提示。</p>
    </section>

    <!-- 免责声明 -->
    <section class="card delay-1">
      <div class="doc-h">免责声明</div>

      <div class="doc-h2">一、数据仅供参考</div>
      <p class="doc-p">本应用中的食物热量与营养成分数据来源于公开的食物成分资料整理，为估算值。实际数值会因食材品种、烹饪方式、份量估算误差而存在偏差，仅供参考。</p>

      <div class="doc-h2">二、不构成医疗或营养建议</div>
      <p class="doc-p">本应用提供的每日热量目标、营养素配比、饮食推荐等内容，均基于通用公式与常识规则计算得出，不构成任何医疗诊断、治疗方案或专业营养指导。请勿将其作为医疗决策依据。</p>

      <div class="doc-h2">三、特殊人群提示</div>
      <p class="doc-p">孕妇、哺乳期女性、未成年人、老年人，以及患有糖尿病、肾病、心血管疾病、进食障碍等疾病的人群，其营养需求具有特殊性。上述人群在使用本应用前，应咨询执业医师或注册营养师。</p>

      <div class="doc-h2">四、责任限制</div>
      <p class="doc-p">因使用或依赖本应用提供的数据与建议而产生的任何直接或间接后果，由使用者自行承担。我们不对数据的绝对准确性、完整性或适用性作出保证。</p>

      <div class="doc-h2">五、智能助手说明</div>
      <p class="doc-p">智能助手的回复由大语言模型生成，可能存在理解偏差或表述错误。对于涉及具体数字与记录的关键操作，请以页面实际展示的数据为准。</p>
    </section>

    <div class="doc-foot">FitLife · 健身饮食管理</div>
  </div>
</template>

<style scoped>
.about {
  padding-top: 0;
}

.doc-top {
  position: sticky;
  top: 0;
  z-index: 5;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 48px;
  margin: 0 -14px;
  padding: 0 14px;
  background: rgba(245, 247, 251, 0.9);
  backdrop-filter: blur(10px);
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
}

.back {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: #fff;
  box-shadow: var(--shadow);
  font-size: 20px;
  line-height: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ink-2);
}

.doc-hero {
  padding: 14px 2px 16px;
}

.doc-hero-title {
  font-size: 22px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.3px;
}

.doc-hero-sub {
  margin-top: 5px;
  font-size: 12px;
  color: var(--ink-3);
}

.doc-h {
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 11px;
  padding-left: 10px;
  position: relative;
}

.doc-h::before {
  content: "";
  position: absolute;
  left: 0;
  top: 3px;
  bottom: 3px;
  width: 3px;
  border-radius: 2px;
  background: linear-gradient(180deg, #8b5cf6, #06b6d4);
}

.doc-h2 {
  margin: 16px 0 7px;
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

.doc-p {
  margin: 0;
  font-size: 13px;
  line-height: 1.78;
  color: var(--ink-2);
  text-align: justify;
}

.doc-li {
  font-size: 13px;
  line-height: 1.78;
  color: var(--ink-2);
  margin-bottom: 5px;
  text-align: justify;
}

.doc-foot {
  margin-top: 20px;
  text-align: center;
  font-size: 11px;
  color: var(--ink-3);
  padding-bottom: 20px;
}
</style>
