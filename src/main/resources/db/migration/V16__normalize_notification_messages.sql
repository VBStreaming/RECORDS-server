UPDATE notifications n
SET message = a.title || CASE n.type
    WHEN 'D_MINUS_7' THEN ' 마감까지 7일 남았습니다.'
    WHEN 'D_MINUS_4' THEN ' 마감까지 4일 남았습니다.'
    WHEN 'D_MINUS_1' THEN ' 마감이 내일입니다.'
    WHEN 'D_DAY' THEN ' 마감이 오늘입니다.'
    WHEN 'BEFORE_DEADLINE' THEN ' 마감까지 ' || CASE n.offset_minutes
        WHEN 10 THEN '10분'
        WHEN 30 THEN '30분'
        ELSE '1시간'
    END || ' 남았습니다.'
END
FROM assignments a
WHERE n.assignment_id = a.id
  AND n.type IN ('D_MINUS_7', 'D_MINUS_4', 'D_MINUS_1', 'D_DAY', 'BEFORE_DEADLINE');
