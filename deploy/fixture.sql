-- Test fixture for verify.py only. The two groups and users come from the real API.
START TRANSACTION;
SET @t = UTC_TIMESTAMP(3);
SET @u = (SELECT id FROM users WHERE username='bob');
SET @m = (SELECT id FROM users WHERE username='mentor');
SELECT group_id, paper_id INTO @g, @p FROM group_papers WHERE withdrawn_at IS NULL;
INSERT INTO comments(group_id,paper_id,author_id,content,created_at)
VALUES (@g,@p,@u,'Question',@t);
SET @parent = LAST_INSERT_ID();
INSERT INTO comments(group_id,paper_id,author_id,parent_id,content,created_at)
VALUES (@g,@p,@m,@parent,'Reply',@t);
INSERT INTO reading_feedback(group_id,paper_id,user_id,content,created_at)
VALUES (@g,@p,@u,'Useful',@t);

-- Synthetic data for constraint tests only. No vector service is used.
INSERT INTO paper_pages(paper_id,page_no,text_content,created_at) VALUES (@p,1,'Local paper',@t);
SET @page = LAST_INSERT_ID();
INSERT INTO paper_chunks(paper_id,paper_page_id,chunk_index,start_offset,end_offset,content,
                         token_count,strategy,embedding_model,created_at)
VALUES (@p,@page,0,0,11,'Local paper',2,'FIXED','fixture',@t);
SET @chunk = LAST_INSERT_ID();
UPDATE papers SET parse_status='READY',page_count=1,index_status='FAILED',index_error='fixture' WHERE id=@p;
INSERT INTO conversations(user_id,paper_id,created_at,updated_at) VALUES (@u,@p,@t,@t);
SET @conv = LAST_INSERT_ID();
INSERT INTO messages(conversation_id,role,content,mode,client_request_id,request_fingerprint,
                     request_status,request_updated_at,created_at)
VALUES (@conv,'USER','Title?','ASK',UUID(),SHA2('Title?',256),'SUCCEEDED',@t,@t);
SET @question = LAST_INSERT_ID();
INSERT INTO messages(conversation_id,role,content,reply_to_message_id,evidence_status,created_at)
VALUES (@conv,'ASSISTANT','Local paper',@question,'SUPPORTED',@t);
INSERT INTO message_citations(message_id,paper_page_id,citation_no,chunk_id,excerpt,created_at)
VALUES (LAST_INSERT_ID(),@page,1,@chunk,'Local paper',@t);
COMMIT;
