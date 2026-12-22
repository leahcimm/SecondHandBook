package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.model.Statistics;
import ntou.cs.secondhandbook.service.StatisticsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// T29 統計。只有管理員能用：沒登入回 401、不是管理員回 403（SecurityConfig 的 /api/admin/**）。
//   GET /api/admin/statistics   書籍和訂單各狀態的數量、已完成訂單的筆數和總金額、一般使用者帳號數
@RestController
@RequestMapping("/api/admin/statistics")
public class AdminStatisticsController {

    @Autowired
    private StatisticsService statisticsService;

    @GetMapping
    public Statistics getStatistics() {
        return statisticsService.getStatistics();
    }
}
