<template>
  <div ref="rootRef" class="guide">
    <!-- ============================== HERO ============================== -->
    <section class="hero" aria-labelledby="guide-title">
      <div class="hero__grid">
        <div class="hero__copy">
          <span class="eyebrow hero__eyebrow"><i class="fas fa-graduation-cap" aria-hidden="true"></i> TEACHER GUIDE · 课件上传</span>
          <h1 id="guide-title" class="hero__title">
            课件上传，<br />
            <span class="hero__hl">两条路。</span>
          </h1>
          <p class="hero__lead">
            手点鼠标，或者把活交给 Agent。挑一条顺手的路，跟着编号图钉走就行。
          </p>

          <div class="hero__routes" role="group" aria-label="选择上传路线">
            <button
              type="button"
              class="route route--manual"
              :class="{ 'is-active': mode === 'all' || mode === 'manual' }"
              :aria-pressed="mode === 'manual'"
              @click="setMode('manual')"
            >
              <span class="route__kicker">
                <span>ROUTE A</span>
                <em>5 步 · ≈ 3 分钟</em>
              </span>
              <strong class="route__name">手动上传</strong>
              <span class="route__desc">打开网页，新建、写正文、发布，所见即所得。</span>
              <span class="route__cta">看手动步骤 <i class="fas fa-arrow-right" aria-hidden="true"></i></span>
              <span class="route__icon" aria-hidden="true"><i class="fas fa-hand-pointer"></i></span>
            </button>

            <button
              type="button"
              class="route route--agent"
              :class="{ 'is-active': mode === 'all' || mode === 'agent' }"
              :aria-pressed="mode === 'agent'"
              @click="setMode('agent')"
            >
              <span class="route__kicker">
                <span>ROUTE B</span>
                <em>4 步 · ≈ 1 分钟</em>
              </span>
              <strong class="route__name">Agent 辅助</strong>
              <span class="route__desc">把令牌和接口清单丢给 Agent，让它自己批量传。</span>
              <span class="route__cta">看 Agent 步骤 <i class="fas fa-arrow-right" aria-hidden="true"></i></span>
              <span class="route__icon" aria-hidden="true"><i class="fas fa-robot"></i></span>
            </button>
          </div>
        </div>

        <!-- 纯 CSS 立体插画 -->
        <div class="hero__art" aria-hidden="true">
          <div class="art">
            <span class="art__sun"></span>
            <div class="art__sheet art__sheet--back"></div>
            <div class="art__sheet art__sheet--mid"></div>

            <div class="art__main">
              <div class="art__bar">
                <span class="art__dots"><i></i><i></i><i></i></span>
                <span>化学平衡的判断.md</span>
              </div>
              <div class="art__body">
                <b>化学平衡的判断</b>
                <div class="art__chips">
                  <em>高中化学</em>
                  <em class="is-lime">已发布 v12</em>
                </div>
                <i class="art__line" style="width: 90%"></i>
                <i class="art__line" style="width: 68%"></i>
                <div class="art__block">
                  <span>【题干1】</span>
                  <i></i><i style="width: 62%"></i>
                </div>
                <div class="art__block art__block--sky">
                  <span>【@1】标准答案</span>
                  <i style="width: 74%"></i>
                </div>
              </div>
            </div>

            <div class="art__stamp">
              <small>已发布</small>
              <strong>v12</strong>
            </div>
            <div class="art__bot">
              <i class="fas fa-robot"></i>
              <span>Agent 传送中…</span>
            </div>
            <span class="art__pin art__pin--a">A</span>
            <span class="art__pin art__pin--b">B</span>
            <span class="art__spark art__spark--1">✦</span>
            <span class="art__spark art__spark--2">✧</span>
            <span class="art__spark art__spark--3">✦</span>
          </div>
        </div>
      </div>
    </section>

    <!-- ============================== 跑马灯 ============================== -->
    <div class="band-clip" aria-hidden="true">
      <div class="band marquee">
        <div class="band__track marquee__track">
          <template v-for="(item, index) in tickerLoop" :key="index">
            <span class="band__item">
              <i class="fas fa-asterisk"></i>{{ item }}
            </span>
          </template>
        </div>
      </div>
    </div>

    <!-- ============================== STICKY 子导航 ============================== -->
    <nav class="guide-sub" aria-label="指南快速切换">
      <div class="guide-sub__inner">
        <div class="seg guide-sub__seg" role="tablist" aria-label="路线筛选">
          <button
            v-for="item in modeOptions"
            :key="item.id"
            type="button"
            role="tab"
            class="seg__btn"
            :class="{ 'is-active': mode === item.id }"
            :aria-selected="mode === item.id"
            @click="setMode(item.id)"
          >
            <i :class="item.icon" aria-hidden="true"></i>
            <span>{{ item.label }}</span>
            <span v-if="item.count" class="seg__count">{{ item.count }}</span>
          </button>
        </div>

        <div class="guide-sub__progress">
          <span class="guide-sub__label">
            <i class="fas fa-circle-check" aria-hidden="true"></i>
            已完成 <b>{{ progressCount.done }}/{{ progressCount.total }}</b>
          </span>
          <div
            class="guide-sub__bar"
            role="progressbar"
            :aria-valuenow="progressCount.done"
            :aria-valuemin="0"
            :aria-valuemax="progressCount.total"
            :aria-label="`本机完成进度 ${progressCount.done}/${progressCount.total}`"
          >
            <span :style="{ width: progressPercent + '%' }"></span>
          </div>
          <button v-if="progressCount.done > 0" type="button" class="guide-sub__reset" @click="resetProgress">
            <i class="fas fa-rotate-left" aria-hidden="true"></i>重置
          </button>
        </div>
      </div>
    </nav>

    <!-- ============================== ROUTE A 手动上传 ============================== -->
    <section v-show="showManual" id="manual" class="route-sec route-sec--manual" aria-labelledby="manual-title">
      <header class="route-head">
        <div class="route-head__sticker" aria-hidden="true">
          <span>ROUTE A</span>
          <i class="fas fa-hand-pointer"></i>
        </div>
        <div class="route-head__copy">
          <h2 id="manual-title">手动上传 <span class="route-head__steps">5 STEPS</span></h2>
          <p>偶尔改一两篇？打开网页，跟着红色图钉点就行。</p>
        </div>
        <div class="route-head__meta">
          <span class="chip chip--lime"><i class="fas fa-clock" aria-hidden="true"></i>约 3 分钟</span>
          <span class="chip"><i class="fas fa-mouse-pointer" aria-hidden="true"></i>全程网页操作</span>
        </div>
      </header>

      <div class="steps">
        <!-- 01 打开课件页 -->
        <GuideStep v-bind="step('manual-open')" :done="isDone('manual-open')" @toggle="toggleStep('manual-open')">
          <GuideShot
            url="learn.be-young.top/#/admin/courseware"
            badge="界面示意"
            tone="butter"
            :zoomed="zoomKey === 'manual-open'"
            @zoom="openZoom('manual-open')"
            @close="closeZoom"
          >
            <GuideMockHeader active="课件">
              <template #pin>
                <GuidePin :n="1" label="点「课件」" tone="red" side="right" style="top: 2px; left: calc(100% + 4px)" />
              </template>
            </GuideMockHeader>
            <GuideMockDirectory mode="fresh">
              <template #pin-new>
                <GuidePin :n="2" label="新建一篇" tone="red" side="left" style="top: 1px; right: calc(100% + 8px)" />
              </template>
              <template #pin-edit>
                <GuidePin :n="3" label="之后改它" tone="red" side="left" style="top: 0; right: calc(100% + 8px)" />
              </template>
            </GuideMockDirectory>
          </GuideShot>
        </GuideStep>

        <!-- 02 新建课件 -->
        <GuideStep v-bind="step('manual-new')" :done="isDone('manual-new')" @toggle="toggleStep('manual-new')">
          <GuideShot
            url="learn.be-young.top/#/admin/courseware"
            badge="新建弹窗"
            tone="butter"
            :zoomed="zoomKey === 'manual-new'"
            @zoom="openZoom('manual-new')"
            @close="closeZoom"
          >
            <GuideMockDialog>
              <template #pin-dir>
                <GuidePin :n="1" label="先选目录" tone="red" side="left" style="top: 0; right: 0" />
              </template>
              <template #pin-name>
                <GuidePin :n="2" label="起个标题" tone="red" side="left" style="top: 0; right: 0" />
              </template>
              <template #pin-submit>
                <GuidePin :n="3" label="发布它" tone="red" side="left" style="top: 2px; right: calc(100% + 10px)" />
              </template>
            </GuideMockDialog>
          </GuideShot>
        </GuideStep>

        <!-- 03 写正文 · 插图片 -->
        <GuideStep v-bind="step('manual-write')" :done="isDone('manual-write')" @toggle="toggleStep('manual-write')">
          <GuideShot
            url="learn.be-young.top/#/admin/editor?articleId=1024"
            badge="编辑器"
            :zoomed="zoomKey === 'manual-write'"
            @zoom="openZoom('manual-write')"
            @close="closeZoom"
          >
            <GuideMockEditor state="dirty">
              <template #pin-image>
                <GuidePin :n="1" label="图片从这插" tone="red" side="top" style="top: -34px; left: 0" />
              </template>
              <template #pin-answer>
                <GuidePin :n="2" label="顺手设答案" tone="red" side="top" style="top: -34px; right: 0" />
              </template>
              <template #pin-code>
                <GuidePin :n="3" label="题干写【题干1】" tone="red" side="left" style="top: 42px; right: 12px" />
              </template>
            </GuideMockEditor>
          </GuideShot>

          <GuideShot
            url="learn.be-young.top/#/admin/editor?articleId=1024"
            badge="插图片弹窗"
            :zoomed="zoomKey === 'manual-image'"
            @zoom="openZoom('manual-image')"
            @close="closeZoom"
          >
            <GuideMockImageModal>
              <template #pin-name>
                <GuidePin :n="4" label="小写英文 + 数字" tone="red" side="right" style="top: 21px; left: calc(100% + 10px)" />
              </template>
              <template #pin-insert>
                <GuidePin :n="5" label="点它插入" tone="red" side="left" style="top: 2px; right: calc(100% + 10px)" />
              </template>
            </GuideMockImageModal>
          </GuideShot>
        </GuideStep>

        <!-- 04 保存并更新 -->
        <GuideStep v-bind="step('manual-save')" :done="isDone('manual-save')" @toggle="toggleStep('manual-save')">
          <GuideShot
            url="learn.be-young.top/#/admin/editor?articleId=1024"
            badge="保存后"
            tone="lime"
            :zoomed="zoomKey === 'manual-save'"
            @zoom="openZoom('manual-save')"
            @close="closeZoom"
          >
            <GuideMockEditor state="saved">
              <template #pin-save>
                <GuidePin :n="1" label="点它保存并更新" tone="red" side="left" style="top: -46px; right: -6px" />
              </template>
              <template #pin-toast>
                <GuidePin :n="2" label="看版本号" tone="red" side="left" style="top: 3px; right: 10px" />
              </template>
            </GuideMockEditor>
          </GuideShot>
        </GuideStep>

        <!-- 05 设置答案（可选） -->
        <GuideStep v-bind="step('manual-answers')" :done="isDone('manual-answers')" @toggle="toggleStep('manual-answers')">
          <GuideShot
            url="learn.be-young.top/#/admin/courseware?tab=answers"
            badge="设置答案"
            :zoomed="zoomKey === 'manual-answers'"
            @zoom="openZoom('manual-answers')"
            @close="closeZoom"
          >
            <GuideMockAnswer>
              <template #pin-question>
                <GuidePin :n="1" label="填标准答案" tone="red" side="left" style="top: 1px; right: 0" />
              </template>
              <template #pin-switch>
                <GuidePin :n="2" label="开自动批阅" tone="red" side="right" style="top: 0; left: calc(100% + 10px)" />
              </template>
              <template #pin-save>
                <GuidePin :n="3" label="最后批量保存" tone="red" side="left" style="top: calc(100% + 8px); right: 0" />
              </template>
            </GuideMockAnswer>
          </GuideShot>
        </GuideStep>
      </div>
    </section>

    <!-- ============================== ROUTE B Agent 辅助 ============================== -->
    <section v-show="showAgent" id="agent" class="route-sec route-sec--agent" aria-labelledby="agent-title">
      <header class="route-head">
        <div class="route-head__sticker route-head__sticker--sky" aria-hidden="true">
          <span>ROUTE B</span>
          <i class="fas fa-robot"></i>
        </div>
        <div class="route-head__copy">
          <h2 id="agent-title">Agent 辅助 <span class="route-head__steps">4 STEPS</span></h2>
          <p>课件多、要批量上新？把令牌和接口清单交给 Agent，让它自己传。</p>
        </div>
        <div class="route-head__meta">
          <span class="chip chip--sky"><i class="fas fa-bolt" aria-hidden="true"></i>一次 12 篇起</span>
          <span class="chip"><i class="fas fa-shield-halved" aria-hidden="true"></i>令牌自带护栏</span>
        </div>
      </header>

      <div class="steps">
        <!-- 01 创建令牌 -->
        <GuideStep v-bind="step('agent-token')" :done="isDone('agent-token')" @toggle="toggleStep('agent-token')">
          <GuideShot
            url="learn.be-young.top/#/admin/me"
            badge="我的 · Agent 接入令牌"
            tone="sky"
            :zoomed="zoomKey === 'agent-token'"
            @zoom="openZoom('agent-token')"
            @close="closeZoom"
          >
            <GuideMockHeader active="我的">
              <template #pin>
                <GuidePin :n="1" label="先进「我的」" tone="blue" side="right" style="top: 2px; left: calc(100% + 4px)" />
              </template>
            </GuideMockHeader>
            <GuideMockToken variant="create">
              <template #pin-create>
                <GuidePin :n="2" label="起名后创建" tone="blue" side="top" style="top: -30px; left: 0" />
              </template>
              <template #pin-copy>
                <GuidePin :n="3" label="只显示一次，先复制" tone="blue" side="left" style="top: 1px; right: 10px" />
              </template>
            </GuideMockToken>
          </GuideShot>
        </GuideStep>

        <!-- 02 交接给 Agent -->
        <GuideStep v-bind="step('agent-handoff')" :done="isDone('agent-handoff')" @toggle="toggleStep('agent-handoff')">
          <GuideShot
            url="agent/agent-guide.md"
            badge="交接卡"
            tone="sky"
            :zoomed="zoomKey === 'agent-handoff'"
            @zoom="openZoom('agent-handoff')"
            @close="closeZoom"
          >
            <GuideMockHandoff>
              <template #pin-env>
                <GuidePin :n="1" label="令牌放这里" tone="blue" side="left" style="top: 1px; right: 0" />
              </template>
              <template #pin-doc>
                <GuidePin :n="2" label="格式规范 + 接口一起给" tone="blue" side="left" style="top: 1px; right: 0" />
              </template>
            </GuideMockHandoff>
          </GuideShot>
          <GuideAgentKit />
        </GuideStep>

        <!-- 03 Agent 自动上传 -->
        <GuideStep v-bind="step('agent-upload')" :done="isDone('agent-upload')" @toggle="toggleStep('agent-upload')">
          <GuideShot
            url="Agent 工作区 · ./courseware"
            badge="流程示意"
            :zoomable="true"
            tone="sky"
            :zoomed="zoomKey === 'agent-pipeline'"
            @zoom="openZoom('agent-pipeline')"
            @close="closeZoom"
          >
            <GuideMockPipeline />
          </GuideShot>

          <GuideShot
            url="Terminal — tutor-base"
            badge="终端输出示意"
            tone="sky"
            :zoomed="zoomKey === 'agent-terminal'"
            @zoom="openZoom('agent-terminal')"
            @close="closeZoom"
          >
            <GuideMockTerminal>
              <template #pin-cmd>
                <GuidePin :n="1" label="先检查令牌" tone="blue" side="left" style="top: 1px; right: 10px" />
              </template>
              <template #pin-ok>
                <GuidePin :n="2" label="版本号 v7" tone="blue" side="left" style="top: 1px; right: 10px" />
              </template>
            </GuideMockTerminal>
          </GuideShot>
        </GuideStep>

        <!-- 04 网页验收 & 吊销 -->
        <GuideStep v-bind="step('agent-verify')" :done="isDone('agent-verify')" @toggle="toggleStep('agent-verify')">
          <GuideShot
            url="learn.be-young.top/#/admin/courseware"
            badge="网页验收"
            tone="lime"
            :zoomed="zoomKey === 'agent-verify'"
            @zoom="openZoom('agent-verify')"
            @close="closeZoom"
          >
            <GuideMockHeader active="课件" />
            <GuideMockDirectory mode="published">
              <template #pin-version>
                <GuidePin :n="1" label="版本号 v7" tone="blue" side="right" style="top: -3px; left: calc(100% + 8px)" />
              </template>
            </GuideMockDirectory>
          </GuideShot>

          <GuideShot
            url="learn.be-young.top/#/admin/me"
            badge="随时吊销"
            :zoomed="zoomKey === 'agent-revoke'"
            @zoom="openZoom('agent-revoke')"
            @close="closeZoom"
          >
            <GuideMockToken variant="manage">
              <template #pin-revoke>
                <GuidePin :n="2" label="不用了就吊销" tone="blue" side="left" style="top: calc(100% + 8px); right: 0" />
              </template>
            </GuideMockToken>
          </GuideShot>
        </GuideStep>
      </div>

      <!-- 安全护栏 -->
      <aside class="guard" aria-label="Agent 令牌安全护栏">
        <div class="guard__lead">
          <span class="guard__icon"><i class="fas fa-shield-halved" aria-hidden="true"></i></span>
          <div>
            <b>令牌有护栏</b>
            <small>放心把整库交给 Agent</small>
          </div>
        </div>
        <ul class="guard__list">
          <li v-for="item in guardItems" :key="item.title">
            <span class="guard__badge" :style="{ background: item.tint }">
              <i :class="item.icon" aria-hidden="true"></i>
            </span>
            <div>
              <b>{{ item.title }}</b>
              <small>{{ item.note }}</small>
            </div>
          </li>
        </ul>
      </aside>
    </section>

    <!-- ============================== 对比 ============================== -->
    <section v-if="mode === 'all'" class="compare" aria-labelledby="compare-title">
      <header class="sec-head">
        <span class="eyebrow">PICK ONE</span>
        <h2 id="compare-title">两条路，怎么选？</h2>
        <p>不是二选一。改一两篇走 A，整科上新走 B；两种方式改的是同一个课件库。</p>
      </header>

      <div class="compare__grid">
        <article class="cmp cmp--manual">
          <header class="cmp__head">
            <span class="cmp__icon"><i class="fas fa-hand-pointer" aria-hidden="true"></i></span>
            <h3>手动上传</h3>
            <span class="chip">ROUTE A</span>
          </header>
          <ul class="cmp__list">
            <li><i class="fas fa-circle-check" aria-hidden="true"></i>偶尔改一两篇，或者临时调排版</li>
            <li><i class="fas fa-circle-check" aria-hidden="true"></i>想边写边看预览再发布</li>
            <li><i class="fas fa-circle-check" aria-hidden="true"></i>不想碰终端和命令行</li>
          </ul>
          <footer class="cmp__foot">
            <span>适合</span>
            <b>零散维护 · 每篇 2~3 分钟</b>
          </footer>
        </article>

        <span class="compare__vs" aria-hidden="true">VS</span>

        <article class="cmp cmp--agent">
          <header class="cmp__head">
            <span class="cmp__icon cmp__icon--agent"><i class="fas fa-robot" aria-hidden="true"></i></span>
            <h3>Agent 辅助</h3>
            <span class="chip chip--sky">ROUTE B</span>
          </header>
          <ul class="cmp__list">
            <li><i class="fas fa-circle-check" aria-hidden="true"></i>整章、整科批量上新，一次十几篇</li>
            <li><i class="fas fa-circle-check" aria-hidden="true"></i>课件已经是 Markdown 文件夹</li>
            <li><i class="fas fa-circle-check" aria-hidden="true"></i>答案和配图想跟着正文一起同步</li>
          </ul>
          <footer class="cmp__foot">
            <span>适合</span>
            <b>批量更新 · 一次 12 篇起</b>
          </footer>
        </article>
      </div>

      <p class="compare__note">
        <i class="fas fa-lightbulb" aria-hidden="true"></i>
        Agent 传完的课件，回网页照样能打开改排版、设答案 —— 两条路随时可以混着用。
      </p>
    </section>

    <!-- ============================== 排错 ============================== -->
    <section class="trouble" aria-labelledby="trouble-title">
      <header class="sec-head">
        <span class="eyebrow">TROUBLESHOOT</span>
        <h2 id="trouble-title">卡住了？对症下药</h2>
        <p>Agent 路线最常见的 4 个报错，看到编号直接对号入座。</p>
      </header>

      <div class="trouble__grid">
        <article v-for="item in troubleItems" :key="item.code" class="tr" :style="{ '--tr-tint': item.tint }">
          <span class="tr__code">{{ item.code }}</span>
          <h3 class="tr__name">{{ item.name }}</h3>
          <p class="tr__cause">{{ item.cause }}</p>
          <p class="tr__fix"><i class="fas fa-arrow-turn-down" aria-hidden="true"></i>{{ item.fix }}</p>
        </article>
      </div>
    </section>

    <!-- ============================== CTA ============================== -->
    <section class="cta" aria-labelledby="cta-title">
      <i class="fas fa-graduation-cap cta__watermark" aria-hidden="true"></i>
      <div class="cta__copy">
        <span class="eyebrow cta__eyebrow">READY?</span>
        <h2 id="cta-title">挑一条路，现在就开始。</h2>
        <p>勾选进度会自动记在这台设备上，下次回来接着走。</p>
      </div>
      <div class="cta__actions">
        <router-link to="/admin/courseware" class="cta__btn cta__btn--butter">
          <i class="fas fa-book-open" aria-hidden="true"></i>去课件页手动上传
        </router-link>
        <router-link to="/admin/me" class="cta__btn cta__btn--lime">
          <i class="fas fa-key" aria-hidden="true"></i>创建 Agent 令牌
        </router-link>
      </div>
    </section>

    <p class="guide__foot">
      <i class="fas fa-circle-info" aria-hidden="true"></i>
      界面示意图仅用于教学演示，字段与按钮以实际页面为准；完成进度只保存在当前浏览器。
    </p>

    <!-- 放大查看时点击四周遮罩关闭 -->
    <Teleport to="body">
      <div v-if="zoomKey" class="guide-scrim" aria-hidden="true" @click="closeZoom"></div>
    </Teleport>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import GuidePin from '@/components/admin/guide/GuidePin.vue'
import GuideShot from '@/components/admin/guide/GuideShot.vue'
import GuideStep from '@/components/admin/guide/GuideStep.vue'
import GuideMockHeader from '@/components/admin/guide/GuideMockHeader.vue'
import GuideMockDirectory from '@/components/admin/guide/GuideMockDirectory.vue'
import GuideMockDialog from '@/components/admin/guide/GuideMockDialog.vue'
import GuideMockEditor from '@/components/admin/guide/GuideMockEditor.vue'
import GuideMockImageModal from '@/components/admin/guide/GuideMockImageModal.vue'
import GuideMockAnswer from '@/components/admin/guide/GuideMockAnswer.vue'
import GuideMockToken from '@/components/admin/guide/GuideMockToken.vue'
import GuideMockHandoff from '@/components/admin/guide/GuideMockHandoff.vue'
import GuideMockPipeline from '@/components/admin/guide/GuideMockPipeline.vue'
import GuideMockTerminal from '@/components/admin/guide/GuideMockTerminal.vue'
import GuideAgentKit from '@/components/admin/guide/GuideAgentKit.vue'
import '@/assets/guide.css'
import {
  AGENT_STEP_IDS,
  GUIDE_STEP_IDS,
  MANUAL_STEP_IDS,
  guideProgressCount,
  loadGuideProgress,
  saveGuideProgress,
  toggleGuideStep
} from '@/utils/guideProgress'
import { showToast } from '@/utils/toast'

const rootRef = ref(null)

// ---------------------------------------------------------------- 路线模式
// 支持从其他页面带 #manual / #agent 直达对应路线，并同步高亮顶部筛选。
const route = useRoute()
function modeFromHash(hash) {
  const key = String(hash || '').replace(/^#/, '')
  return key === 'manual' || key === 'agent' ? key : ''
}
const mode = ref(modeFromHash(route.hash) || 'all')
watch(() => route.hash, (hash) => {
  const next = modeFromHash(hash)
  if (next) mode.value = next
})
const modeOptions = [
  { id: 'all', label: '全部', icon: 'fas fa-layer-group' },
  { id: 'manual', label: '手动上传', icon: 'fas fa-hand-pointer', count: MANUAL_STEP_IDS.length },
  { id: 'agent', label: 'Agent 辅助', icon: 'fas fa-robot', count: AGENT_STEP_IDS.length }
]
const showManual = computed(() => mode.value !== 'agent')
const showAgent = computed(() => mode.value !== 'manual')

function setMode(next) {
  const target = mode.value === next && next !== 'all' ? 'all' : next
  const changed = mode.value !== target
  mode.value = target
  if (!changed) return
  nextTick(() => scrollToTarget(target))
}

function scrollToTarget(target) {
  const reduceMotion = typeof window.matchMedia === 'function'
    && window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const behavior = reduceMotion ? 'auto' : 'smooth'
  if (target === 'all') {
    const el = rootRef.value
    if (!el) return
    const top = el.getBoundingClientRect().top + window.scrollY - 86
    window.scrollTo({ top: Math.max(0, top), behavior })
    return
  }
  const section = document.getElementById(target)
  if (section) section.scrollIntoView({ behavior, block: 'start' })
}

// ---------------------------------------------------------------- 步骤文案
const STEPS = {
  'manual-open': {
    n: '01', tone: 'manual', title: '打开「课件」页', line: '点顶部「课件」，看到你的课件目录。'
  },
  'manual-new': {
    n: '02', tone: 'manual', title: '新建一篇课件', line: '点「新建课件」，选目录、填标题，直接发布。'
  },
  'manual-write': {
    n: '03', tone: 'manual', title: '写正文 · 插图片', line: '在编辑器里写 Markdown；图片先上传，再自动写进正文。'
  },
  'manual-save': {
    n: '04', tone: 'manual', title: '保存并更新', line: '点「保存并更新」，看到版本号变了就发布成功。'
  },
  'manual-answers': {
    n: '05', tone: 'manual', optional: true, title: '设置答案', line: '写上标准答案、打开自动批阅，最后记得批量保存。'
  },
  'agent-token': {
    n: '01', tone: 'agent', title: '在「我的」创建令牌', line: '起个名字、选 30 天；令牌只显示一次，马上复制。'
  },
  'agent-handoff': {
    n: '02', tone: 'agent', title: '把令牌和交接卡交给 Agent', line: '不用拉仓库：粘贴令牌，一键复制交接卡给 AI，它会读在线规范。'
  },
  'agent-upload': {
    n: '03', tone: 'agent', title: 'Agent 先预检，再自动上传', line: '它会自己检查格式、修正错误，推送课件和答案，看到版本号就成。'
  },
  'agent-verify': {
    n: '04', tone: 'agent', title: '网页验收 & 随时吊销', line: '回「课件」看版本号；不用了就在「我的」一键吊销。'
  }
}

function step(id) {
  return STEPS[id]
}

// ---------------------------------------------------------------- 本地进度
const storage = (() => {
  try {
    return window.localStorage
  } catch {
    return null
  }
})()

const doneIds = ref(loadGuideProgress(storage))

function isDone(id) {
  return doneIds.value.includes(id)
}

function toggleStep(id) {
  doneIds.value = saveGuideProgress(storage, toggleGuideStep(doneIds.value, id))
}

function resetProgress() {
  doneIds.value = saveGuideProgress(storage, [])
  showToast('已清空本机上的指南进度', 'info')
}

const visibleSteps = computed(() => {
  if (mode.value === 'manual') return MANUAL_STEP_IDS
  if (mode.value === 'agent') return AGENT_STEP_IDS
  return GUIDE_STEP_IDS
})

const progressCount = computed(() => guideProgressCount(doneIds.value, visibleSteps.value))
const progressPercent = computed(() => (
  progressCount.value.total > 0
    ? Math.round((progressCount.value.done / progressCount.value.total) * 100)
    : 0
))

// ---------------------------------------------------------------- 放大查看
const zoomKey = ref('')
let lastBodyOverflow = ''

function onZoomKeydown(event) {
  if (event.key === 'Escape') closeZoom()
}

function openZoom(key) {
  if (zoomKey.value) return
  zoomKey.value = key
  lastBodyOverflow = document.body.style.overflow
  document.body.style.overflow = 'hidden'
  window.addEventListener('keydown', onZoomKeydown)
}

function closeZoom() {
  if (!zoomKey.value) return
  zoomKey.value = ''
  document.body.style.overflow = lastBodyOverflow
  window.removeEventListener('keydown', onZoomKeydown)
}

onMounted(() => {
  // 从其他页面带 ?open=manual 之类进入时，不强制切换；这里只负责清理可能残留的滚动锁
  if (document.body.style.overflow === 'hidden' && !zoomKey.value) {
    document.body.style.overflow = ''
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onZoomKeydown)
  if (zoomKey.value) {
    zoomKey.value = ''
    document.body.style.overflow = lastBodyOverflow
  }
})

// ---------------------------------------------------------------- 文案数据
const tickerSource = [
  '手动上传 · 5 步',
  'Agent 辅助 · 4 步',
  '令牌只看自己的课件',
  '最长 90 天自动过期',
  '一键吊销',
  '改密码全部失效',
  '版本号实时可查',
  '答案配图一起同步'
]
const tickerLoop = [...tickerSource, ...tickerSource]

const guardItems = [
  { title: '只看自己的课件', note: '越权访问直接 403', icon: 'fas fa-user-lock', tint: 'var(--lime)' },
  { title: '最长 90 天过期', note: '到期自动失效', icon: 'fas fa-hourglass-half', tint: 'var(--butter)' },
  { title: '一键吊销', note: '在「我的」随时停用', icon: 'fas fa-ban', tint: 'var(--pink)' },
  { title: '改密码全部失效', note: '重置后须重新创建', icon: 'fas fa-key', tint: 'var(--sky)' }
]

const troubleItems = [
  {
    code: '401',
    name: 'invalid_api_token',
    cause: '令牌填错、已过期或被吊销。',
    fix: '到「我的 → Agent 接入令牌」重新创建，更新环境变量。',
    tint: 'var(--butter)'
  },
  {
    code: '403',
    name: 'api_token_scope_forbidden',
    cause: 'Agent 碰了不属于你的课件或管理接口。',
    fix: '只让它操作自己名下的课件，检查 --subject 是否写错。',
    tint: 'var(--sky)'
  },
  {
    code: '409',
    name: 'courseware_release_conflict',
    cause: '网页刚改过同一篇，版本对不上。',
    fix: '先 pull 拉最新版本，再重新 push。',
    tint: 'var(--pink)'
  },
  {
    code: '429',
    name: 'rate_limited',
    cause: '短时间请求太密，被限流了。',
    fix: '等一分钟再试，批量上传不用抢跑。',
    tint: 'var(--lime)'
  }
]
</script>

<style scoped>
.guide {
  position: relative;
  display: flex;
  flex-direction: column;
  padding-top: 4px;
}

/* ============================== HERO ============================== */
.hero {
  position: relative;
  margin-top: 6px;
  border: 2px solid var(--ink);
  border-radius: 26px;
  background-color: var(--paper-1);
  background-image: radial-gradient(rgba(28, 26, 20, 0.1) 1px, transparent 1.3px);
  background-size: 18px 18px;
  box-shadow: 8px 8px 0 var(--ink);
  overflow: hidden;
}

.hero::before {
  content: '';
  position: absolute;
  right: -80px;
  bottom: -110px;
  width: 320px;
  height: 320px;
  border-radius: 50%;
  background: var(--sky);
  border: 2px solid var(--ink);
  opacity: 0.55;
  pointer-events: none;
}

.hero::after {
  content: '';
  position: absolute;
  left: -70px;
  top: -90px;
  width: 220px;
  height: 220px;
  border-radius: 50%;
  background: var(--butter);
  border: 2px solid var(--ink);
  opacity: 0.6;
  pointer-events: none;
}

.hero__grid {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(0, 0.92fr);
  gap: clamp(18px, 3vw, 40px);
  align-items: center;
  padding: clamp(22px, 4vw, 46px);
}

.hero__copy { display: flex; flex-direction: column; align-items: flex-start; }

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 11px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  color: var(--ink);
  font-family: var(--font-mono);
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.1em;
  box-shadow: 2px 2px 0 var(--ink);
}

.hero__eyebrow { background: var(--lime); }
.hero__eyebrow i { font-size: 0.7rem; }

.hero__title {
  margin: 16px 0 0;
  font-family: var(--font-display);
  font-size: clamp(2.5rem, 5vw, 4.35rem);
  font-weight: 800;
  line-height: 0.98;
  letter-spacing: -0.03em;
  color: var(--ink);
}

.hero__hl {
  position: relative;
  display: inline-block;
  color: var(--vermilion);
  padding-right: 0.08em;
}

.hero__hl::after {
  content: '';
  position: absolute;
  left: 4px;
  right: 2px;
  bottom: 0.02em;
  height: 0.16em;
  border-radius: 999px;
  background: var(--butter);
  border: 1.5px solid var(--ink);
  z-index: -1;
  transform: rotate(-1.2deg);
}

.hero__lead {
  max-width: 30em;
  margin: 16px 0 0;
  color: var(--text-2);
  font-size: clamp(0.95rem, 1.3vw, 1.08rem);
  line-height: 1.75;
}

.hero__routes {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  width: 100%;
  margin-top: 22px;
}

.route {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  padding: 15px 16px 14px;
  border: 2px solid var(--ink);
  border-radius: 18px;
  text-align: left;
  color: var(--ink);
  box-shadow: 4px 4px 0 var(--ink);
  transition: transform 0.2s var(--ease-out), box-shadow 0.2s var(--ease-out), opacity 0.2s ease, filter 0.2s ease;
}

.route--manual { background: var(--butter); }
.route--agent { background: var(--sky); }

.route:hover {
  transform: translate(-2px, -2px);
  box-shadow: 6px 6px 0 var(--ink);
}

.route:active { transform: translate(1px, 1px); box-shadow: 2px 2px 0 var(--ink); }

.route:not(.is-active) {
  opacity: 0.55;
  filter: saturate(0.55);
  transform: scale(0.985);
}

.route:not(.is-active):hover {
  opacity: 0.9;
  filter: saturate(0.85);
  transform: translate(-1px, -1px) scale(0.99);
}

.route:focus-visible {
  outline: 3px solid var(--cobalt);
  outline-offset: 3px;
}

.route__kicker {
  display: flex;
  align-items: center;
  gap: 7px;
  font-family: var(--font-mono);
  font-size: 0.64rem;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.route__kicker em {
  font-style: normal;
  padding: 2px 6px;
  border: 1px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  letter-spacing: 0;
}

.route__name {
  font-family: var(--font-display);
  font-size: clamp(1.25rem, 2vw, 1.6rem);
  font-weight: 800;
  line-height: 1.15;
  letter-spacing: -0.01em;
}

.route__desc {
  font-size: 0.8rem;
  line-height: 1.55;
  color: rgba(28, 26, 20, 0.78);
  padding-right: 34px;
}

.route__cta {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  font-family: var(--font-mono);
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.route__cta i { transition: transform 0.2s var(--ease-out); }
.route:hover .route__cta i { transform: translateX(4px); }

.route__icon {
  position: absolute;
  right: 12px;
  top: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border: 1.5px solid var(--ink);
  border-radius: 11px;
  background: var(--paper-1);
  box-shadow: 2px 2px 0 var(--ink);
  font-size: 0.95rem;
  transform: rotate(4deg);
}

/* ---------- HERO 插画 ---------- */
.hero__art { display: flex; justify-content: center; }

.art {
  position: relative;
  width: min(100%, 430px);
  height: 356px;
}

.art__sun {
  position: absolute;
  right: 4%;
  top: -10%;
  width: 230px;
  height: 230px;
  border: 2px solid var(--ink);
  border-radius: 50%;
  background: repeating-conic-gradient(var(--butter) 0 11deg, #ffd764 11deg 22deg);
  animation: g-spin 48s linear infinite;
}

.art__sheet {
  position: absolute;
  width: 68%;
  height: 76%;
  border: 2px solid var(--ink);
  border-radius: 18px;
}

.art__sheet--back {
  right: 2%;
  top: 9%;
  background: var(--paper-2);
  box-shadow: 6px 6px 0 var(--ink);
  transform: rotate(7deg);
}

.art__sheet--mid {
  left: 3%;
  top: 15%;
  background: var(--sky);
  box-shadow: 5px 5px 0 var(--ink);
  transform: rotate(-8deg);
}

.art__main {
  position: absolute;
  left: 13%;
  top: 5%;
  width: 72%;
  border: 2px solid var(--ink);
  border-radius: 18px;
  background: var(--paper-1);
  box-shadow: 8px 8px 0 var(--ink);
  transform: rotate(-2.5deg);
  overflow: hidden;
  animation: g-float 5.5s ease-in-out infinite;
}

.art__bar {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 30px;
  padding: 0 10px;
  border-bottom: 1.5px solid var(--ink);
  background: var(--paper-2);
  font-family: var(--font-mono);
  font-size: 9px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
}

.art__dots { display: inline-flex; gap: 4px; flex: none; }
.art__dots i { display: block; width: 8px; height: 8px; border: 1px solid var(--ink); border-radius: 50%; background: var(--vermilion); }
.art__dots i:nth-child(2) { background: var(--butter); }
.art__dots i:nth-child(3) { background: var(--lime); }

.art__body {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px 14px 15px;
}

.art__body > b {
  font-family: var(--font-display);
  font-size: clamp(1rem, 1.5vw, 1.22rem);
  font-weight: 800;
  line-height: 1.15;
}

.art__chips { display: flex; flex-wrap: wrap; gap: 5px; }

.art__chips em {
  font-style: normal;
  padding: 2px 7px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  font-size: 8.5px;
  font-weight: 800;
  line-height: 1.2;
}

.art__chips em.is-lime { background: var(--lime); }

.art__line {
  display: block;
  height: 6px;
  border-radius: 999px;
  background: var(--paper-3);
}

.art__block {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 7px 8px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: #f4fbd8;
}

.art__block--sky { background: #e3f3fc; }

.art__block span {
  font-family: var(--font-mono);
  font-size: 8.5px;
  font-weight: 700;
}

.art__block i {
  display: block;
  width: 86%;
  height: 5px;
  border-radius: 999px;
  background: rgba(28, 26, 20, 0.28);
}

.art__stamp {
  position: absolute;
  right: 0;
  bottom: 4%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 88px;
  height: 88px;
  border: 2px solid var(--ink);
  border-radius: 50%;
  background: var(--vermilion);
  color: #fff;
  box-shadow: 4px 4px 0 var(--ink);
  transform: rotate(10deg);
  outline: 2px dashed var(--ink);
  outline-offset: -8px;
}

.art__stamp small {
  font-family: var(--font-mono);
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.art__stamp strong {
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 800;
  line-height: 1;
}

.art__bot {
  position: absolute;
  left: -2%;
  bottom: 3%;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 12px;
  border: 2px solid var(--ink);
  border-radius: 14px;
  background: var(--lime);
  box-shadow: 4px 4px 0 var(--ink);
  transform: rotate(-3deg);
  font-size: 10px;
  font-weight: 800;
  white-space: nowrap;
  animation: g-wiggle 4.5s ease-in-out infinite;
}

.art__bot i { font-size: 15px; }

.art__pin {
  position: absolute;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border: 2px solid var(--ink);
  border-radius: 50%;
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 800;
  box-shadow: 3px 3px 0 var(--ink);
}

.art__pin--a { left: 1%; top: 4%; background: var(--butter); transform: rotate(-8deg); }
.art__pin--b { left: 4%; top: 54%; background: var(--pink); transform: rotate(6deg); }

.art__spark {
  position: absolute;
  font-size: 20px;
  color: var(--ink);
}

.art__spark--1 { right: 10%; top: 2%; color: var(--cobalt); }
.art__spark--2 { left: 30%; bottom: 6%; color: var(--vermilion); font-size: 16px; }
.art__spark--3 { right: 30%; top: 48%; color: var(--teal); font-size: 14px; }

@keyframes g-spin { to { transform: rotate(360deg); } }
@keyframes g-float { 0%, 100% { transform: rotate(-2.5deg) translateY(0); } 50% { transform: rotate(-1.2deg) translateY(-6px); } }
@keyframes g-wiggle { 0%, 100% { transform: rotate(-3deg); } 50% { transform: rotate(1.5deg); } }

/* ============================== 跑马灯 ============================== */
.band-clip {
  overflow: hidden;
  margin: 18px -10px 0;
  padding: 10px 0 12px;
}

.band {
  border-top: 2px solid var(--ink);
  border-bottom: 2px solid var(--ink);
  background: var(--ink);
  color: var(--paper-1);
  transform: rotate(-0.8deg);
}

.band__track { padding: 9px 0; gap: 16px; }

.band__item {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-family: var(--font-display);
  font-size: 0.82rem;
  font-weight: 800;
  letter-spacing: 0.06em;
  white-space: nowrap;
}

.band__item i {
  font-size: 0.62rem;
  color: var(--lime);
}

.band__item:nth-child(2n) i { color: var(--butter); }
.band__item:nth-child(3n) i { color: var(--sky); }

/* ============================== STICKY 子导航 ============================== */
.guide-sub {
  position: sticky;
  top: 66px;
  z-index: 90;
  margin: 8px -24px 0;
  padding: 0 24px;
  background: rgba(243, 236, 221, 0.93);
  border-top: 1.5px solid var(--ink);
  border-bottom: 1.5px solid var(--ink);
  backdrop-filter: blur(10px);
}

.guide-sub__inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px 16px;
  max-width: 1320px;
  margin: 0 auto;
  padding: 9px 0;
  min-height: 56px;
}

.guide-sub__seg { flex-wrap: nowrap; }
.guide-sub__seg .seg__btn { white-space: nowrap; }

.guide-sub__progress {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.guide-sub__label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 0.8rem;
  font-weight: 700;
  color: var(--text-2);
  white-space: nowrap;
}

.guide-sub__label i { color: var(--teal); }
.guide-sub__label b { font-family: var(--font-mono); font-size: 0.82rem; color: var(--ink); }

.guide-sub__bar {
  width: clamp(90px, 13vw, 190px);
  height: 10px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  overflow: hidden;
}

.guide-sub__bar span {
  display: block;
  height: 100%;
  border-right: 1.5px solid var(--ink);
  background: repeating-linear-gradient(45deg, var(--lime) 0 6px, #d9f76b 6px 12px);
  transition: width 0.35s var(--ease-out);
}

.guide-sub__reset {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  color: var(--text-2);
  font-size: 0.72rem;
  font-weight: 700;
  white-space: nowrap;
  cursor: pointer;
  transition: background var(--dur-fast), box-shadow var(--dur-fast), color var(--dur-fast);
}

.guide-sub__reset:hover {
  background: var(--butter);
  color: var(--ink);
  box-shadow: 2px 2px 0 var(--ink);
}

/* ============================== 路线区块 ============================== */
.route-sec {
  padding-top: 40px;
  scroll-margin-top: 150px;
}

.route-head {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
}

.route-head__sticker {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  width: 86px;
  height: 86px;
  flex: none;
  border: 2px solid var(--ink);
  border-radius: 22px;
  background: var(--butter);
  box-shadow: 5px 5px 0 var(--ink);
  transform: rotate(-5deg);
}

.route-head__sticker span {
  font-family: var(--font-mono);
  font-size: 0.62rem;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.route-head__sticker i { font-size: 1.55rem; }

.route-head__sticker--sky { background: var(--sky); }

.route-head__copy { min-width: 0; flex: 1 1 260px; }

.route-head__copy h2 {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin: 0;
  font-family: var(--font-display);
  font-size: clamp(1.85rem, 3.2vw, 2.6rem);
  font-weight: 800;
  line-height: 1.05;
  letter-spacing: -0.02em;
}

.route-head__steps {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  font-family: var(--font-mono);
  font-size: 0.64rem;
  font-weight: 700;
  letter-spacing: 0.1em;
}

.route-head__copy p {
  margin: 8px 0 0;
  color: var(--text-2);
  font-size: 0.95rem;
  line-height: 1.65;
}

.route-head__meta {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}

.steps {
  display: flex;
  flex-direction: column;
  gap: 44px;
  margin-top: 30px;
}

/* ============================== 安全护栏 ============================== */
.guard {
  display: grid;
  grid-template-columns: 190px minmax(0, 1fr);
  align-items: center;
  gap: 16px;
  margin-top: 46px;
  padding: 16px 18px;
  border: 2px solid var(--ink);
  border-radius: 22px;
  background: var(--paper-1);
  box-shadow: 6px 6px 0 var(--ink);
}

.guard__lead {
  display: flex;
  align-items: center;
  gap: 11px;
}

.guard__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
  flex: none;
  border: 1.5px solid var(--ink);
  border-radius: 14px;
  background: var(--cobalt);
  color: #fff;
  font-size: 1.1rem;
  box-shadow: 3px 3px 0 var(--ink);
  transform: rotate(-4deg);
}

.guard__lead div { display: flex; flex-direction: column; line-height: 1.25; }
.guard__lead b { font-family: var(--font-display); font-size: 1.12rem; font-weight: 800; }
.guard__lead small { color: var(--text-3); font-size: 0.72rem; margin-top: 3px; }

.guard__list {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 9px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.guard__list li {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  border: 1.5px solid var(--ink);
  border-radius: 13px;
  background: var(--paper-0);
  min-width: 0;
}

.guard__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  flex: none;
  border: 1.5px solid var(--ink);
  border-radius: 9px;
  font-size: 0.75rem;
}

.guard__list div { display: flex; flex-direction: column; gap: 1px; min-width: 0; }
.guard__list b { font-size: 0.8rem; font-weight: 800; line-height: 1.3; }
.guard__list small { font-size: 0.68rem; color: var(--text-3); line-height: 1.35; }

/* ============================== 区块标题 ============================== */
.sec-head {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
}

.sec-head h2 {
  margin: 2px 0 0;
  font-family: var(--font-display);
  font-size: clamp(1.7rem, 2.8vw, 2.3rem);
  font-weight: 800;
  line-height: 1.1;
  letter-spacing: -0.02em;
}

.sec-head p {
  margin: 0;
  max-width: 46em;
  color: var(--text-2);
  font-size: 0.93rem;
  line-height: 1.7;
}

/* ============================== 对比 ============================== */
.compare {
  margin-top: 54px;
  padding-top: 42px;
  border-top: 2px dashed var(--line-strong);
}

.compare__grid {
  position: relative;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
  margin-top: 24px;
}

.compare__vs {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%) rotate(-6deg);
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 54px;
  height: 54px;
  border: 2px solid var(--ink);
  border-radius: 50%;
  background: var(--vermilion);
  color: #fff;
  font-family: var(--font-display);
  font-size: 1rem;
  font-weight: 800;
  box-shadow: 3px 3px 0 var(--ink);
}

.cmp {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 22px 24px 20px;
  border: 2px solid var(--ink);
  border-radius: 22px;
  box-shadow: 5px 5px 0 var(--ink);
  transition: transform 0.2s var(--ease-out), box-shadow 0.2s var(--ease-out);
}

.cmp:hover {
  transform: translate(-2px, -2px);
  box-shadow: 7px 7px 0 var(--ink);
}

.cmp--manual { background: #fff5d6; }
.cmp--agent { background: #e6f4fd; }

.cmp__head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.cmp__head h3 {
  margin: 0;
  font-family: var(--font-display);
  font-size: 1.45rem;
  font-weight: 800;
  letter-spacing: -0.01em;
}

.cmp__head .chip { margin-left: auto; font-family: var(--font-mono); font-size: 0.62rem; }

.cmp__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 42px;
  height: 42px;
  flex: none;
  border: 1.5px solid var(--ink);
  border-radius: 13px;
  background: var(--butter);
  box-shadow: 3px 3px 0 var(--ink);
  font-size: 1rem;
  transform: rotate(-4deg);
}

.cmp__icon--agent { background: var(--lime); transform: rotate(3deg); }

.cmp__list {
  display: flex;
  flex-direction: column;
  gap: 9px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.cmp__list li {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  font-size: 0.92rem;
  line-height: 1.55;
  color: var(--text-1);
}

.cmp__list i {
  margin-top: 0.2em;
  font-size: 0.85rem;
  color: var(--ink);
}

.cmp--agent .cmp__list i { color: var(--cobalt); }

.cmp__foot {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: auto;
  padding-top: 12px;
  border-top: 1.5px dashed var(--line-strong);
  font-size: 0.82rem;
}

.cmp__foot span {
  padding: 2px 8px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  font-family: var(--font-mono);
  font-size: 0.62rem;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.cmp__foot b { font-weight: 800; }

.compare__note {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  margin: 18px 0 0;
  padding: 12px 15px;
  border: 1.5px solid var(--ink);
  border-radius: 14px;
  background: var(--paper-1);
  font-size: 0.86rem;
  line-height: 1.6;
  color: var(--text-2);
}

.compare__note i { color: var(--vermilion); margin-top: 0.25em; }

/* ============================== 排错 ============================== */
.trouble {
  margin-top: 54px;
  padding-top: 42px;
  border-top: 2px dashed var(--line-strong);
}

.trouble__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-top: 24px;
}

.tr {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 16px 16px 15px;
  border: 2px solid var(--ink);
  border-radius: 18px;
  background: var(--paper-1);
  box-shadow: 4px 4px 0 var(--ink);
  transition: transform 0.2s var(--ease-out), box-shadow 0.2s var(--ease-out);
}

.tr:hover {
  transform: translate(-2px, -2px);
  box-shadow: 6px 6px 0 var(--ink);
}

.tr__code {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  align-self: flex-start;
  min-width: 52px;
  height: 34px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: var(--tr-tint, var(--butter));
  font-family: var(--font-display);
  font-size: 1.15rem;
  font-weight: 800;
  box-shadow: 2px 2px 0 var(--ink);
  transform: rotate(-3deg);
}

.tr__name {
  margin: 4px 0 0;
  font-family: var(--font-mono);
  font-size: 0.82rem;
  font-weight: 700;
  word-break: break-all;
  line-height: 1.4;
}

.tr__cause {
  margin: 0;
  color: var(--text-2);
  font-size: 0.84rem;
  line-height: 1.55;
}

.tr__fix {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin: 2px 0 0;
  padding-top: 9px;
  border-top: 1.5px dashed var(--line-strong);
  font-size: 0.8rem;
  font-weight: 600;
  line-height: 1.5;
  color: var(--text-1);
}

.tr__fix i {
  margin-top: 0.2em;
  font-size: 0.78rem;
  transform: rotate(90deg);
  color: var(--vermilion);
}

/* ============================== CTA ============================== */
.cta {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 22px;
  flex-wrap: wrap;
  margin-top: 52px;
  padding: 28px 30px;
  border: 2px solid var(--ink);
  border-radius: 24px;
  background: var(--cobalt);
  color: var(--paper-1);
  box-shadow: 8px 8px 0 var(--ink);
  overflow: hidden;
}

.cta__watermark {
  position: absolute;
  right: 14px;
  bottom: -26px;
  font-size: 9rem;
  color: rgba(255, 253, 246, 0.12);
  transform: rotate(-10deg);
  pointer-events: none;
}

.cta__copy { position: relative; z-index: 1; min-width: 240px; flex: 1 1 300px; }

.cta__eyebrow {
  background: var(--butter);
  color: var(--ink);
  box-shadow: 2px 2px 0 var(--ink);
}

.cta__copy h2 {
  margin: 12px 0 0;
  font-family: var(--font-display);
  font-size: clamp(1.6rem, 2.8vw, 2.2rem);
  font-weight: 800;
  line-height: 1.12;
  letter-spacing: -0.01em;
}

.cta__copy p {
  margin: 8px 0 0;
  font-size: 0.88rem;
  line-height: 1.6;
  color: rgba(255, 253, 246, 0.82);
}

.cta__actions {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.cta__btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 44px;
  padding: 0 18px;
  border: 2px solid var(--ink);
  border-radius: 999px;
  color: var(--ink);
  font-size: 0.9rem;
  font-weight: 800;
  white-space: nowrap;
  box-shadow: 4px 4px 0 var(--ink);
  transition: transform 0.18s var(--ease-out), box-shadow 0.18s var(--ease-out);
}

.cta__btn:hover { transform: translate(-2px, -2px); box-shadow: 6px 6px 0 var(--ink); }
.cta__btn:active { transform: translate(1px, 1px); box-shadow: 2px 2px 0 var(--ink); }
.cta__btn--butter { background: var(--butter); }
.cta__btn--lime { background: var(--lime); }

.guide__foot {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  gap: 7px;
  margin: 20px 0 0;
  color: var(--text-3);
  font-size: 0.76rem;
  line-height: 1.6;
  text-align: center;
}

.guide__foot i { margin-top: 0.25em; }

/* 放大查看遮罩（Teleport 到 body，仍带 scoped 标记） */
.guide-scrim {
  position: fixed;
  inset: 0;
  z-index: 410;
  background: rgba(28, 26, 20, 0.55);
  backdrop-filter: blur(4px);
  animation: g-fade 0.2s ease;
}

@keyframes g-fade {
  from { opacity: 0; }
  to { opacity: 1; }
}

/* ============================== 响应式 ============================== */
@media (max-width: 1080px) {
  .guard { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .guard__list { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .trouble__grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 980px) {
  .hero__grid { grid-template-columns: minmax(0, 1fr); }
  .hero__art { order: -1; }
  .art { height: 280px; max-width: 360px; }
  .art__main { left: 14%; width: 70%; }
  .art__sun { width: 180px; height: 180px; }
  .art__stamp { width: 72px; height: 72px; }
  .art__stamp strong { font-size: 21px; }
}

@media (max-width: 900px) {
  .guide-sub { top: 60px; margin: 8px -16px 0; padding: 0 16px; }
  .guide-sub__inner { padding: 8px 0; min-height: 0; }
}

@media (max-width: 720px) {
  .hero { border-radius: 20px; box-shadow: 5px 5px 0 var(--ink); }
  .hero__routes { grid-template-columns: minmax(0, 1fr); }
  .route__desc { padding-right: 44px; }
  .route-sec { padding-top: 32px; }
  .steps { gap: 36px; margin-top: 24px; }
  .route-head__sticker { width: 68px; height: 68px; border-radius: 18px; box-shadow: 4px 4px 0 var(--ink); }
  .route-head__sticker i { font-size: 1.2rem; }
  .route-head__copy p { font-size: 0.86rem; }
  .guard { margin-top: 36px; padding: 14px; border-radius: 18px; box-shadow: 4px 4px 0 var(--ink); }
  .compare, .trouble { margin-top: 40px; padding-top: 30px; }
  .compare__grid { grid-template-columns: minmax(0, 1fr); gap: 14px; }
  .compare__vs { top: 50%; }
  .cmp { padding: 18px 18px 16px; border-radius: 18px; }
  .cta { margin-top: 38px; padding: 22px 18px; border-radius: 20px; box-shadow: 5px 5px 0 var(--ink); }
  .trouble__grid { grid-template-columns: minmax(0, 1fr); }
}

@media (max-width: 560px) {
  .guide-sub__inner { flex-direction: column; align-items: stretch; }
  .guide-sub__seg { width: 100%; }
  .guide-sub__seg .seg__btn { flex: 1 1 0; justify-content: center; padding-inline: 4px; }
  .guide-sub__seg .seg__btn i { display: none; }
  .guide-sub__progress { justify-content: space-between; }
  .guide-sub__bar { flex: 1; width: auto; }
  .guard__list { grid-template-columns: minmax(0, 1fr); }
  .hero__art { display: none; }
  .hero__title { font-size: clamp(2.2rem, 11vw, 3rem); }
  .cta__actions { width: 100%; flex-direction: column; }
  .cta__btn { justify-content: center; }
  .cmp__head { flex-wrap: wrap; }
  .cmp__head .chip { margin-left: 0; }
}

@media (prefers-reduced-motion: reduce) {
  .art__sun, .art__main, .art__bot { animation: none; }
  .guide-scrim { animation: none; }
  .route, .cmp, .tr, .cta__btn, .guide-sub__bar span { transition: none; }
}
</style>