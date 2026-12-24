import { IconClock, IconBookmark } from './Icons.jsx';
import { formatReadingDuration } from '../utils/format.js';

export default function ReadingInsights({ insights }) {
  const max = Math.max(1, ...insights.week.map((item) => item.seconds));
  return (
    <section className="editorial-insights glass-card" id="reading-insights" aria-label="阅读洞察">
      <div className="insights-heading">
        <div>
          <span className="editorial-eyebrow">Reading Insights</span>
          <h2>阅读洞察</h2>
        </div>
        <span className="insights-streak">
          <IconBookmark size={14} />
          连续 {insights.streak} 天
        </span>
      </div>
      <div className="insights-metrics">
        <div className="insight-metric">
          <IconClock size={16} />
          <strong>{formatReadingDuration(insights.totalSeconds)}</strong>
          <span>累计阅读</span>
        </div>
        <div className="insight-metric">
          <strong>{insights.finished}</strong>
          <span>已读完</span>
        </div>
        <div className="insight-metric">
          <strong>{insights.reading}</strong>
          <span>正在读</span>
        </div>
        <div className="insight-metric">
          <strong>{insights.average}%</strong>
          <span>平均进度</span>
        </div>
      </div>
      <div className="insights-week" aria-label="最近七天阅读时长">
        {insights.week.map((day) => (
          <div className="insight-day" key={day.date}>
            <span className="insight-bar-track">
              <span className="insight-bar" style={{ height: `${Math.max(4, Math.round((day.seconds / max) * 100))}%` }} />
            </span>
            <span className="insight-day-label">{day.date.slice(5)}</span>
          </div>
        ))}
      </div>
      {insights.recent?.length ? (
        <div className="insights-recent" aria-label="最近阅读活动">
          <span className="insights-recent-label">最近活动</span>
          <div className="insights-recent-list">
            {insights.recent.map((item) => (
              <div className="insights-recent-item" key={item.id}>
                <span className="insights-recent-name">{item.name}</span>
                <span className="insights-recent-progress">{item.percent}%</span>
              </div>
            ))}
          </div>
        </div>
      ) : null}
      <p className="insights-note">本周阅读 {formatReadingDuration(insights.weekSeconds)} · 仅在本机统计，不离开你的设备</p>
    </section>
  );
}
