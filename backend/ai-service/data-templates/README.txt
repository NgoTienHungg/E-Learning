TEMPLATE DU LIEU NOI BO CHO AI RAG

Muc dich
- Cac file trong thu muc nay la khung de dien noi dung that tu bai giang.
- KHONG upload cac file template trong thu muc nay vao khoa hoc va KHONG index
  chung vao FAISS khi con placeholder [ ... ].
- Moi tai lieu hoan chinh can duoc gan vao dung bai hoc trong khoa hoc.

Thu tu lam
1. Dien lesson_manifest.csv: mot dong cho moi bai hoc/video.
2. Moi video, tao transcript theo video_transcript_template.txt; nghe/kiem tra lai
   thuat ngu, cong thuc, ten cong cu va code.
3. Bo sung lesson_document_template.txt neu bai co tai lieu, vi du hoac huong dan.
4. Neu co quiz, dung chapter_quiz_learning_template.txt de ghi muc tieu, goi y va
   giai thich kien thuc. Khong ghi dap an chuan/answer key trong tai lieu hoc vien
   co the truy xuat.
5. Luu moi tai lieu thanh TXT hoac DOCX, sau do gan/upload vao dung lesson.
6. Khi noi dung cac bai da duoc gan day du, chay backfill sync published mot lan.
7. Kiem tra documentsFound, documentsIndexed, chunksIndexed va xem chunks.json.

Quy tac noi dung
- Chi ghi thong tin co trong bai giang/tai lieu goc; khong tu bo sung chi tiet
  khong duoc giang vien xac nhan.
- Xoa placeholder, loi chuyen giong, loi OCR va noi dung trung lap truoc khi upload.
- Giu nguyen cong thuc, lenh, ten menu, phien ban phan mem va vi du quan trong.
- Ghi ro ten khoa hoc, chuong, bai hoc va loai nguon o dau tai lieu.
- Khong dua thong tin ca nhan hoc vien, diem so hoac lich su chat vao day.

Pipeline hien tai nhan tai lieu PDF, DOCX va TXT gan voi lesson. Video thuan
(MP4/MOV) va quiz trong database chua duoc doc truc tiep boi luong sync hien tai.
Voi video, can co transcript/phu de dang TXT/DOCX truoc.
